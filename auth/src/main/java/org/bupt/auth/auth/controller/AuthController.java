
package org.bupt.auth.auth.controller;

import org.bupt.auth.auth.dto.*;
import org.bupt.auth.auth.service.JwtService;
import org.bupt.auth.common.exception.ErrorCode;
import org.bupt.auth.common.exception.BusinessException;
import org.bupt.auth.common.response.R;
import org.bupt.auth.user.entity.User;
import org.bupt.auth.user.service.UserService;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.Map;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private static final String REFRESH_COOKIE = "refreshToken";

    private static final Duration REFRESH_TTL =
            Duration.ofDays(7);

    private final UserService userService;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;

    @Value("${auth.cookie.secure:true}")
    private boolean cookieSecure;

    public AuthController(
            UserService userService,
            JwtService jwtService,
            PasswordEncoder passwordEncoder) {

        this.userService = userService;
        this.jwtService = jwtService;
        this.passwordEncoder = passwordEncoder;
    }

    // 创建持久化 HttpOnly Cookie
    private void setRefreshCookie(
            HttpServletResponse response,
            String refreshToken) {

        ResponseCookie cookie = ResponseCookie
                .from(REFRESH_COOKIE, refreshToken)
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Lax")
                .path("/auth")
                .maxAge(REFRESH_TTL)
                .build();

        response.addHeader(
                HttpHeaders.SET_COOKIE,
                cookie.toString()
        );
    }

    // 清除 Refresh Token Cookie
    private void clearRefreshCookie(
            HttpServletResponse response) {

        ResponseCookie cookie = ResponseCookie
                .from(REFRESH_COOKIE, "")
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Lax")
                .path("/auth")
                .maxAge(Duration.ZERO)
                .build();

        response.addHeader(
                HttpHeaders.SET_COOKIE,
                cookie.toString()
        );
    }

    // 登录
    @PostMapping("/login")
    public R<Map<String, String>> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletResponse response) {

        User user = userService.findByUsername(
                request.username()
        );

        if (user == null) {
            throw new BusinessException(
                    ErrorCode.INVALID_CREDENTIALS
            );
        }

        if (!passwordEncoder.matches(
                request.password(),
                user.getPassword())) {

            throw new BusinessException(
                    ErrorCode.INVALID_CREDENTIALS
            );
        }

        LoginResponse tokens = jwtService.login(user);

        // Refresh Token 只放 Cookie
        setRefreshCookie(
                response,
                tokens.refreshToken()
        );

        // 响应体只返回 Access Token
        return R.ok(Map.of(
                "accessToken",
                tokens.accessToken()
        ));
    }

    // 刷新双 Token
    @PostMapping("/refresh")
    public R<Map<String, String>> refresh(
            @CookieValue(
                    name = REFRESH_COOKIE,
                    required = false
            ) String refreshToken,
            HttpServletResponse response) {

        if (refreshToken == null || refreshToken.isBlank()) {
            throw new BusinessException(
                    ErrorCode.UNAUTHORIZED
            );
        }

        LoginResponse tokens = jwtService.refresh(refreshToken);

        // 更新持久化 Cookie
        setRefreshCookie(
                response,
                tokens.refreshToken()
        );

        // 只返回新的 Access Token
        return R.ok(Map.of(
                "accessToken",
                tokens.accessToken()
        ));
    }

    // 退出登录
    @PostMapping("/logout")
    public R<Void> logout(
            @CookieValue(
                    name = REFRESH_COOKIE,
                    required = false
            ) String refreshToken,
            HttpServletResponse response) {

        try {
            if (refreshToken != null && !refreshToken.isBlank()) {
                jwtService.logout(refreshToken);
            }
        } finally {
            clearRefreshCookie(response);
        }

        return R.ok();
    }

    // 获取用户信息
    @GetMapping("/info")
    public R<User> getInfo(
            @AuthenticationPrincipal String userId) {

        return R.ok(
                userService.findById(Long.valueOf(userId))
        );
    }
}
