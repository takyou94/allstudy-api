package com.allstudy.api.domain.auth.dto;

public record AuthResponse(
        String accessToken,
        long expiresInMs,
        UserProfileResponse user
) {
}