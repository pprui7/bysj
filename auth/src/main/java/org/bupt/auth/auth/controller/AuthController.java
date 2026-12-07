package org.bupt.auth.auth.controller;

import org.bupt.auth.auth.dto.*;
import org.bupt.auth.auth.service.JwtService;
import org.bupt.auth.common.exception.ErrorCode;
import org.bupt.auth.common.exception.BusinessException;
import org.bupt.auth.common.response.R;
import org.bupt.auth.user.entity.User;
import org.bupt.auth.user.service.UserService;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final UserService userService;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;

    public AuthController(
            UserService userService,
            JwtService jwtService,
            PasswordEncoder passwordEncoder) {

        this.userService = userService;
        this.jwtService = jwtService;
        this.passwordEncoder = passwordEncoder;
    }

    @PostMapping("/login")
    public R<LoginResponse> login(
            @Valid @RequestBody LoginRequest request) {

        User user = userService.findByUsername(
                request.username()
        );
        if (user == null) {
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
        }
        if (!passwordEncoder.matches(
                request.password(),
                user.getPassword())) {
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
        }

        return R.ok(jwtService.login(user));
    }

    @PostMapping("/refresh")
    public R<LoginResponse> refresh(
            @Valid @RequestBody RefreshRequest request) {

        return R.ok(
                jwtService.refresh(request.refreshToken())
        );
    }

    @PostMapping("/logout")
    public R<Void> logout(
            @Valid @RequestBody RefreshRequest request) {

        jwtService.logout(request.refreshToken());

        return R.ok();
    }

    @GetMapping("/info")
    public R<User> getInfo(
            @AuthenticationPrincipal String userId) {

        return R.ok(userService.findById(
                Long.valueOf(userId))
        );
    }

}
