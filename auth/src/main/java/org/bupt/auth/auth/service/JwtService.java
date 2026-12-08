package org.bupt.auth.auth.service;

import org.bupt.auth.auth.dto.LoginResponse;
import org.bupt.auth.user.entity.User;
import org.bupt.auth.user.service.UserService;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class JwtService {

    private final JwtEncoder encoder;
    private final JwtDecoder accessDecoder;
    private final JwtDecoder refreshDecoder;
    private final StringRedisTemplate redis;
    private final UserService userService;

    private final String issuer;
    private final String audience;

    private final Duration accessTtl =
            Duration.ofMinutes(15);

    private final Duration refreshTtl =
            Duration.ofDays(7);

    private static final String REDIS_PREFIX = "refresh:";

    // 创建会话和设置 TTL 必须一起完成，避免留下永不过期的会话。
    private static final DefaultRedisScript<Long> CREATE_SCRIPT =
            new DefaultRedisScript<>("""
            if redis.call('EXISTS', KEYS[1]) == 1 then
                return 0
            end

            redis.call('HSET', KEYS[1], 'token', ARGV[1], 'userId', ARGV[2])
            redis.call('PEXPIRE', KEYS[1], ARGV[3])
            return 1
        """, Long.class);

    // 仅允许当前 Refresh Token 读取会话身份，检查和读取不可分离。
    private static final DefaultRedisScript<String> READ_REFRESH_SCRIPT =
            new DefaultRedisScript<>("""
            if redis.call('HGET', KEYS[1], 'token') ~= ARGV[1] then
                return nil
            end

            return redis.call('HGET', KEYS[1], 'userId')
        """, String.class);

    // 数据库查询在 Redis 之外；提交轮换时再次核对 Token 和用户身份。
    private static final DefaultRedisScript<Long> ROTATE_SCRIPT =
            new DefaultRedisScript<>("""
            if redis.call('HGET', KEYS[1], 'token') ~= ARGV[1]
                or redis.call('HGET', KEYS[1], 'userId') ~= ARGV[4] then
                return 0
            end

            redis.call('HSET', KEYS[1], 'token', ARGV[2])
            redis.call('PEXPIRE', KEYS[1], ARGV[3])

            return 1
        """, Long.class);

    // 比较和删除在同一个脚本中，避免误删并发刷新后的会话。
    private static final DefaultRedisScript<Long> LOGOUT_SCRIPT =
            new DefaultRedisScript<>("""
            if redis.call('HGET', KEYS[1], 'token') ~= ARGV[1] then
                return 0
            end

            return redis.call('DEL', KEYS[1])
        """, Long.class);

    public JwtService(
            JwtEncoder encoder,
            JwtDecoder accessDecoder,
            JwtDecoder refreshDecoder,
            StringRedisTemplate redis,
            UserService userService,
            org.springframework.core.env.Environment env) {

        this.encoder = encoder;
        this.accessDecoder = accessDecoder;
        this.refreshDecoder = refreshDecoder;
        this.redis = redis;
        this.userService = userService;

        this.issuer = env.getRequiredProperty("auth.jwt.issuer");
        this.audience = env.getRequiredProperty("auth.jwt.audience");
    }

    // =========================
    // 1. 创建 Access Token
    // =========================

    private String createAccessToken(User user, String sid) {

        Instant now = Instant.now();

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .audience(List.of(audience))
                .issuedAt(now)
                .expiresAt(now.plus(accessTtl))
                .subject(user.getId().toString())
                .claim("username", user.getUsername())
                .claim("realName", user.getRealName())
                .claim("role", user.getRole().name())
                .claim("sid", sid)
                .claim("token_use", "access")
                .build();

        return encoder.encode(
                JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)
        ).getTokenValue();
    }

    // =========================
    // 2. 创建 Refresh Token
    // =========================

    private String createRefreshToken(String sid) {

        Instant now = Instant.now();

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .audience(List.of(audience))
                .issuedAt(now)
                .expiresAt(now.plus(refreshTtl))
                .id(UUID.randomUUID().toString())
                .claim("sid", sid)
                .claim("token_use", "refresh")
                .build();

        return encoder.encode(
                JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)
        ).getTokenValue();
    }

    // =========================
    // 3. 登录，创建双 Token
    // =========================

    public LoginResponse login(User user) {

        String sid = UUID.randomUUID().toString();

        String accessToken =
                createAccessToken(user, sid);

        String refreshToken =
                createRefreshToken(sid);

        String key = REDIS_PREFIX + sid;

        Long result = redis.execute(
                CREATE_SCRIPT,
                List.of(key),
                refreshToken,
                user.getId().toString(),
                String.valueOf(refreshTtl.toMillis())
        );

        if (!Long.valueOf(1).equals(result)) {
            throw new IllegalStateException("无法创建登录会话");
        }

        return new LoginResponse(
                accessToken,
                refreshToken
        );
    }

    // =========================
    // 4. 刷新双 Token
    // =========================

    public LoginResponse refresh(String oldToken) {

        // 验证 Refresh Token 的签名、有效期和类型
        Jwt jwt = refreshDecoder.decode(oldToken);

        String sid = jwt.getClaimAsString("sid");

        if (sid == null || sid.isBlank()) {
            throw new JwtException("缺少会话 ID");
        }

        String key = REDIS_PREFIX + sid;

        // 原子校验当前令牌并读取用户 ID；不提前消费令牌。
        String userId = redis.execute(
                READ_REFRESH_SCRIPT,
                List.of(key),
                oldToken
        );

        if (userId == null) {
            throw new JwtException("Refresh Token 已失效");
        }

        // 从数据库重新获取用户信息
        User user = userService.findById(
                Long.valueOf(userId)
        );

        // 创建新双 Token
        String newAccessToken =
                createAccessToken(user, sid);

        String newRefreshToken =
                createRefreshToken(sid);

        // 原子替换 Redis 中的旧 Refresh Token
        Long result = redis.execute(
                ROTATE_SCRIPT,
                List.of(key),
                oldToken,
                newRefreshToken,
                String.valueOf(refreshTtl.toMillis()),
                userId
        );

        if (!Long.valueOf(1).equals(result)) {
            throw new JwtException(
                    "Refresh Token 已使用或失效"
            );
        }

        return new LoginResponse(
                newAccessToken,
                newRefreshToken
        );
    }

    // =========================
    // 5. 验证 Access Token
    // =========================

    public Jwt validateAccessToken(String token) {

        Jwt jwt = accessDecoder.decode(token);

        String sid = jwt.getClaimAsString("sid");

        // EXISTS 是单条 Redis 命令，本身已是原子操作。
        if (sid == null || sid.isBlank() || !Boolean.TRUE.equals(
                redis.hasKey(REDIS_PREFIX + sid))) {
            throw new JwtException("登录会话已失效");
        }

        return jwt;
    }

    // =========================
    // 6. 退出登录
    // =========================

    public void logout(String refreshToken) {

        Jwt jwt = refreshDecoder.decode(refreshToken);

        String sid = jwt.getClaimAsString("sid");

        if (sid == null || sid.isBlank()) {
            throw new JwtException("会话 ID 无效");
        }

        String key = REDIS_PREFIX + sid;

        // 只删除与当前 Token 匹配的会话；已轮换或已删除时保持幂等。
        redis.execute(LOGOUT_SCRIPT, List.of(key), refreshToken);
    }
}
