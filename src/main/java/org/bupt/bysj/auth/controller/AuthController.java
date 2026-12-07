package org.bupt.bysj.auth.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.bupt.bysj.auth.service.AuthService;
import org.bupt.bysj.auth.service.JwtService;
import org.bupt.bysj.common.exception.BusinessException;
import org.bupt.bysj.common.exception.ErrorCode;
import org.bupt.bysj.common.response.R;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.Map;

/**
 * Login/refresh return the access JWT as a string; the refresh JWT stays in an HttpOnly cookie.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {
    public record LoginRequest(@NotBlank @Size(max = 64) String username,
                               @NotBlank @Size(max = 72) String password) {
        @Override
        public String toString() {
            return "LoginRequest[redacted]";
        }
    }

    public record ChangePasswordRequest(@NotBlank @Size(max = 72) String oldPassword,
                                        @NotBlank @Size(min = 10, max = 72) String newPassword) {
        @Override
        public String toString() {
            return "ChangePasswordRequest[redacted]";
        }
    }

    private final AuthService auth;
    private final JwtService jwt;
    private final CsrfTokenRepository csrf;
    private final boolean secureCookie;

    public AuthController(AuthService auth, JwtService jwt, CsrfTokenRepository csrf,
                          @Value("${auth.cookie-secure:true}") boolean secureCookie) {
        this.auth = auth;
        this.jwt = jwt;
        this.csrf = csrf;
        this.secureCookie = secureCookie;
    }

    @GetMapping("/csrf")
    public R<Map<String, String>> csrf(CsrfToken token) {
        return R.ok(Map.of("headerName", token.getHeaderName(), "token", token.getToken()));
    }

    @PostMapping("/login")
    public R<String> login(@Valid @RequestBody LoginRequest body, HttpServletRequest request, HttpServletResponse response) {
        var user = auth.login(body.username(), body.password());
        String access = jwt.createAccess(user);
        refreshCookie(response, jwt.createRefresh(user), jwt.refreshLifetime());
        csrf.saveToken(null, request, response);
        return R.ok(access);
    }

    @PostMapping("/refresh")
    public R<String> refresh(@CookieValue(name = "refresh_token", required = false) String refresh,
                             HttpServletResponse response) {
        if (refresh == null || refresh.isBlank()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        try {
            Jwt fresh = jwt.rotateRefresh(refresh);
            String access = jwt.createAccess(fresh);
            refreshCookie(response, fresh.getTokenValue(), jwt.refreshLifetime());
            return R.ok(access);
        } catch (JwtException ex) {
            // A losing concurrent response must not erase the winner's new cookie.
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
    }

    @GetMapping("/me")
    public R<Map<String, Object>> me(@AuthenticationPrincipal Jwt token) {
        return R.ok(Map.of("id", Long.valueOf(token.getSubject()), "username", token.getClaimAsString("username"),
                "realName", token.getClaimAsString("realName"), "role", token.getClaimAsString("role")));
    }

    @PostMapping("/logout")
    public R<Void> logout(@CookieValue(name = "refresh_token", required = false) String refresh,
                          HttpServletRequest request, HttpServletResponse response) {
        jwt.revokeRefresh(refresh);
        refreshCookie(response, "", Duration.ZERO);
        csrf.saveToken(null, request, response);
        return R.ok(null);
    }

    @PostMapping("/change-password")
    public R<Void> changePassword(@AuthenticationPrincipal Jwt token, @Valid @RequestBody ChangePasswordRequest body,
                                  @CookieValue(name = "refresh_token", required = false) String refresh,
                                  HttpServletRequest request, HttpServletResponse response) {
        auth.changePassword(Long.valueOf(token.getSubject()), body.oldPassword(), body.newPassword(), refresh);
        refreshCookie(response, "", Duration.ZERO);
        csrf.saveToken(null, request, response);
        return R.ok(null);
    }

    private void refreshCookie(HttpServletResponse response, String value, Duration maxAge) {
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from("refresh_token", value).httpOnly(true)
                .secure(secureCookie).sameSite("Lax").path("/api/auth").maxAge(maxAge).build().toString());
    }
}
