
package org.bupt.auth.auth.controller;

import org.bupt.auth.auth.dto.*;
import org.bupt.auth.auth.service.JwtService;
import org.bupt.common.exception.ErrorCode;
import org.bupt.common.exception.BusinessException;
import org.bupt.common.response.R;
import org.bupt.auth.user.entity.User;
import org.bupt.auth.user.service.UserService;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.Cookie;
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

    private static final String REFRESH_COOKIE_PREFIX = "refreshToken_";
    private static final String TAB_HEADER = "X-Tab-Session";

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
            String tabId,
            String refreshToken) {

        ResponseCookie cookie = ResponseCookie
                .from(cookieName(tabId), refreshToken)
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
            HttpServletResponse response,
            String tabId) {

        ResponseCookie cookie = ResponseCookie
                .from(cookieName(tabId), "")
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

    private String cookieName(String tabId) {
        if (tabId == null || !tabId.matches("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}")) {
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        }
        return REFRESH_COOKIE_PREFIX + tabId.replace("-", "");
    }

    private String refreshCookie(HttpServletRequest request, String tabId) {
        String name = cookieName(tabId);
        if (request.getCookies() == null) return null;
        for (Cookie cookie : request.getCookies()) {
            if (name.equals(cookie.getName())) return cookie.getValue();
        }
        return null;
    }

    // 登录
    @PostMapping("/login")
    public R<Map<String, String>> login(
            @Valid @RequestBody LoginRequest request,
            @RequestHeader(value = TAB_HEADER, required = false) String tabId,
            HttpServletResponse response) {
        cookieName(tabId);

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
                tabId,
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
            @RequestHeader(value = TAB_HEADER, required = false) String tabId,
            HttpServletRequest request,
            HttpServletResponse response) {
        String refreshToken = refreshCookie(request, tabId);

        if (refreshToken == null || refreshToken.isBlank()) {
            throw new BusinessException(
                    ErrorCode.UNAUTHORIZED
            );
        }

        LoginResponse tokens = jwtService.refresh(refreshToken);

        // 更新持久化 Cookie
        setRefreshCookie(
                response,
                tabId,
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
            @RequestHeader(value = TAB_HEADER, required = false) String tabId,
            HttpServletRequest request,
            HttpServletResponse response) {
        String refreshToken = refreshCookie(request, tabId);

        try {
            if (refreshToken != null && !refreshToken.isBlank()) {
                jwtService.logout(refreshToken);
            }
        } finally {
            clearRefreshCookie(response, tabId);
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
