package org.bupt.bysj.auth.service;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.bupt.bysj.auth.entity.Role;
import org.bupt.bysj.auth.entity.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

import javax.crypto.spec.SecretKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

/** Validates access locally; Redis tracks the current refresh JWT for each login. */
@Service
public class JwtService {
    private final JwtEncoder encoder;
    private final JwtDecoder accessDecoder;
    private final JwtDecoder refreshDecoder;
    private final String issuer;
    private final String audience;
    private final Duration accessTtl;
    private final Duration refreshTtl;
    private final StringRedisTemplate redis;
    // One key per login. Compare and replace atomically so a refresh can only succeed once.
    private static final DefaultRedisScript<Long> ROTATE = new DefaultRedisScript<>("""
            if redis.call('GET', KEYS[1]) ~= ARGV[1] then return 0 end
            redis.call('SET', KEYS[1], ARGV[2], 'PX', ARGV[3])
            return 1
            """, Long.class);

    public JwtService(@Value("${auth.jwt.secret}") String secret,
                      @Value("${auth.jwt.issuer:bysj}") String issuer,
                      @Value("${auth.jwt.audience:bysj-web}") String audience,
                      @Value("${auth.jwt.access-ttl:15m}") Duration accessTtl,
                      @Value("${auth.jwt.refresh-ttl:7d}") Duration refreshTtl,
                      StringRedisTemplate redis) {
        byte[] keyBytes;
        try { keyBytes = Base64.getDecoder().decode(secret); }
        catch (IllegalArgumentException ex) { throw new IllegalStateException("JWT_SECRET must be Base64"); }
        if (keyBytes.length < 32) throw new IllegalStateException("JWT_SECRET must contain at least 32 random bytes");
        if (issuer.isBlank() || audience.isBlank() || accessTtl.toSeconds() < 1 || refreshTtl.compareTo(accessTtl) < 0)
            throw new IllegalStateException("Invalid JWT issuer, audience or lifetimes");
        this.issuer = issuer;
        this.audience = audience;
        this.accessTtl = accessTtl;
        this.refreshTtl = refreshTtl;
        this.redis = redis;
        var key = new SecretKeySpec(keyBytes, "HmacSHA256");
        encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        accessDecoder = decoder(key, "access");
        refreshDecoder = decoder(key, "refresh");
    }

    public String createAccess(User user) {
        return issue(user.getId().toString(), user.getUsername(), user.getRealName(), user.getRole().name(),
                "access", Instant.now().plus(accessTtl), null);
    }

    public String createRefresh(User user) {
        String token = issue(user.getId().toString(), user.getUsername(), user.getRealName(), user.getRole().name(),
                "refresh", Instant.now().plus(refreshTtl), UUID.randomUUID().toString());
        Jwt refresh = refreshDecoder.decode(token);
        redis.opsForValue().set(refreshKey(refresh), refresh.getId(), remaining(refresh));
        return token;
    }

    public Jwt decodeAccess(String token) { return accessDecoder.decode(token); }

    public String createAccess(Jwt refresh) {
        return issue(refresh.getSubject(), refresh.getClaimAsString("username"), refresh.getClaimAsString("realName"),
                refresh.getClaimAsString("role"), "access", Instant.now().plus(accessTtl), null);
    }

    public Jwt rotateRefresh(String token) {
        Jwt old = refreshDecoder.decode(token);
        String replacement = issue(old.getSubject(), old.getClaimAsString("username"), old.getClaimAsString("realName"),
                old.getClaimAsString("role"), "refresh", Instant.now().plus(refreshTtl), old.getClaimAsString("sid"));
        Jwt fresh = refreshDecoder.decode(replacement);
        Long rotated = redis.execute(ROTATE, List.of(refreshKey(old)), old.getId(), fresh.getId(),
                Long.toString(remaining(fresh).toMillis()));
        if (!Long.valueOf(1).equals(rotated)) throw new BadJwtException("Refresh token no longer active");
        return fresh;
    }

    public void revokeRefresh(String token) {
        if (token == null || token.isBlank()) return;
        Jwt refresh;
        try { refresh = refreshDecoder.decode(token); }
        catch (JwtException ex) { return; }
        // Revoke this login, including a replacement created by a concurrent refresh.
        redis.delete(refreshKey(refresh));
    }

    private String refreshKey(Jwt refresh) {
        return "bysj:auth:refresh:" + refresh.getClaimAsString("sid");
    }

    private Duration remaining(Jwt refresh) {
        Duration ttl = Duration.between(Instant.now(), refresh.getExpiresAt());
        if (ttl.isNegative() || ttl.isZero()) throw new BadJwtException("Token expired");
        return ttl;
    }

    public Duration refreshLifetime() { return refreshTtl; }

    private String issue(String userId, String username, String realName, String role, String type, Instant expires, String sid) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        expires = expires.truncatedTo(ChronoUnit.SECONDS);
        if (!expires.isAfter(now)) throw new BadJwtException("Token expired");
        var claims = JwtClaimsSet.builder().issuer(issuer).audience(List.of(audience)).subject(userId)
                .issuedAt(now).expiresAt(expires).id(UUID.randomUUID().toString())
                .claim("username", username).claim("realName", realName).claim("role", role).claim("token_use", type);
        if (sid != null) claims.claim("sid", sid);
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).type("JWT").build(), claims.build())).getTokenValue();
    }

    private JwtDecoder decoder(SecretKeySpec key, String type) {
        var decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer(issuer),
                token -> validateClaims(token, type)));
        return decoder;
    }

    private OAuth2TokenValidatorResult validateClaims(Jwt token, String type) {
        try {
            Instant now = Instant.now();
            if (!token.getAudience().contains(audience) || !type.equals(token.getClaimAsString("token_use"))
                    || token.getExpiresAt() == null || !token.getExpiresAt().isAfter(now)
                    || token.getIssuedAt() == null || token.getIssuedAt().isAfter(now.plusSeconds(30))
                    || !token.getExpiresAt().isAfter(token.getIssuedAt()) || Long.parseLong(token.getSubject()) <= 0
                    || token.getClaimAsString("username").isBlank() || token.getClaimAsString("realName").isBlank())
                return invalid();
            UUID.fromString(token.getId());
            if ("refresh".equals(type)) UUID.fromString(token.getClaimAsString("sid"));
            Role.valueOf(token.getClaimAsString("role"));
            return OAuth2TokenValidatorResult.success();
        } catch (RuntimeException ex) { return invalid(); }
    }

    private OAuth2TokenValidatorResult invalid() {
        return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Invalid JWT", null));
    }
}
