package org.bupt.bysj.auth.service;

import org.bupt.bysj.auth.entity.User;
import org.bupt.bysj.auth.repository.UserRepository;
import org.bupt.bysj.common.exception.BusinessException;
import org.bupt.bysj.common.exception.ErrorCode;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

/** Database operations are limited to checking login credentials and changing passwords. */
@Service
public class AuthService {
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final JwtService jwt;
    private final String dummyHash;

    public AuthService(UserRepository users, PasswordEncoder passwords, JwtService jwt) {
        this.users = users;
        this.passwords = passwords;
        this.jwt = jwt;
        dummyHash = passwords.encode(UUID.randomUUID().toString());
    }

    @Transactional(readOnly = true)
    public User login(String username, String password) {
        if (!withinPasswordLimit(password)) throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
        User user = users.findByUsername(username).orElse(null);
        boolean matches = passwords.matches(password, user == null ? dummyHash : user.getPasswordHash());
        if (user == null || !matches || !user.isEnabled()) throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
        return user;
    }

    @Transactional
    public void changePassword(Long userId, String oldPassword, String newPassword, String refresh) {
        if (newPassword == null || newPassword.isBlank() || newPassword.length() < 10
                || !withinPasswordLimit(newPassword) || newPassword.equals(oldPassword))
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        User user = users.lockById(userId).orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        if (!user.isEnabled()) throw new BusinessException(ErrorCode.UNAUTHORIZED);
        if (!withinPasswordLimit(oldPassword) || !passwords.matches(oldPassword, user.getPasswordHash()))
            throw new BusinessException(ErrorCode.OLD_PASSWORD_INVALID);
        user.changePassword(passwords.encode(newPassword), Instant.now());
        // Redis failure rolls back the password update. Access JWTs remain valid until expiry.
        jwt.revokeRefresh(refresh);
    }

    private boolean withinPasswordLimit(String password) {
        return password != null && password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }
}
