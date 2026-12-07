
package org.bupt.auth.auth.controller;

import org.bupt.auth.auth.dto.*;
import org.bupt.auth.auth.service.JwtService;
import org.bupt.auth.common.exception.ErrorCode;
import org.bupt.auth.common.exception.BusinessException;
import org.bupt.auth.common.response.R;
import org.bupt.auth.user.entity.User;
import org.bupt.auth.user.service.UserService;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import org.springframework.security.oauth2.jwt.JwtException;

import java.time.Duration;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final UserService userService;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.cookie.secure:false}")
    private boolean cookieSecure;

    public AuthController(
            UserService userService,
            JwtService jwtService,
            PasswordEncoder passwordEncoder) {

        this.userService = userService;
        this.jwtService = jwtService;
        this.passwordEncoder = passwordEncoder;
    }

    // 设置 Access Token Cookie
    private void setAccessCookie(
            HttpServletResponse response,
            String token) {

        ResponseCookie cookie = ResponseCookie
                .from("accessToken", token)
                .httpOnly(true)
                .secure(cookieSecure)
                .path("/")
                .sameSite("Lax")
                .maxAge(Duration.ofMinutes(15))
                .build();

        response.addHeader(
                HttpHeaders.SET_COOKIE,
                cookie.toString()
        );
    }

    // 设置 Refresh Token Cookie
    private void setRefreshCookie(
            HttpServletResponse response,
            String token) {

        ResponseCookie cookie = ResponseCookie
                .from("refreshToken", token)
                .httpOnly(true)
                .secure(cookieSecure)
                .path("/auth")
                .sameSite("Lax")
                .maxAge(Duration.ofDays(7))
                .build();

        response.addHeader(
                HttpHeaders.SET_COOKIE,
                cookie.toString()
        );
    }

    // 清除 Cookie
    private void clearCookies(HttpServletResponse response) {

        ResponseCookie accessCookie = ResponseCookie
                .from("accessToken", "")
                .httpOnly(true)
                .secure(cookieSecure)
                .path("/")
                .sameSite("Lax")
                .maxAge(Duration.ZERO)
                .build();

        ResponseCookie refreshCookie = ResponseCookie
                .from("refreshToken", "")
                .httpOnly(true)
                .secure(cookieSecure)
                .path("/auth")
                .sameSite("Lax")
                .maxAge(Duration.ZERO)
                .build();

        response.addHeader(
                HttpHeaders.SET_COOKIE,
                accessCookie.toString()
        );

        response.addHeader(
                HttpHeaders.SET_COOKIE,
                refreshCookie.toString()
        );
    }

    // 登录
    @PostMapping("/login")
    public R<Void> login(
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

        setAccessCookie(response, tokens.accessToken());
        setRefreshCookie(response, tokens.refreshToken());

        // Token 不再通过 JSON 返回
        return R.ok();
    }

    // 刷新 Token
    @PostMapping("/refresh")
    public R<Void> refresh(
            @CookieValue(
                    name = "refreshToken",
                    required = false
            ) String refreshToken,
            HttpServletResponse response) {

        if (refreshToken == null || refreshToken.isBlank()) {
            clearCookies(response);
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }

        try {
            LoginResponse tokens = jwtService.refresh(refreshToken);

            // 更新两个 Cookie
            setAccessCookie(response, tokens.accessToken());
            setRefreshCookie(response, tokens.refreshToken());

            return R.ok();

        } catch (JwtException | IllegalArgumentException exception) {
            clearCookies(response);
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
    }

    // 退出登录
    @PostMapping("/logout")
    public R<Void> logout(
            @CookieValue(
                    name = "refreshToken",
                    required = false
            ) String refreshToken,
            HttpServletResponse response) {

        try {
            if (refreshToken != null && !refreshToken.isBlank()) {
                jwtService.logout(refreshToken);
            }
        } catch (JwtException | IllegalArgumentException ignored) {
            // Token 已失效时仍然清除浏览器 Cookie
        } finally {
            clearCookies(response);
        }

        return R.ok();
    }

    // 获取当前用户信息
    @GetMapping("/info")
    public R<User> getInfo(
            @AuthenticationPrincipal String userId) {

        return R.ok(
                userService.findById(Long.valueOf(userId))
        );
    }
}
