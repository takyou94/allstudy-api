package com.allstudy.api.domain.auth.dto;

public record UserProfileResponse(
        Long userId,
        String email,
        String userName,
        String nickname,
        String profileImage,
        String postalCode,
        String roadAddress,
        String jibunAddress,
        String detailAddress,
        String roleCode,
        int roleLevel
) {
}