package org.bupt.auth.auth.dto;

public record LoginResponse(
        String accessToken,
        String refreshToken
) {}