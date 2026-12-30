package com.allstudy.api.domain.auth.dto;

/**
 * DB 조회 전용 내부 레코드 (passwordHash 포함 — API 응답으로 직접 반환 금지)
 */
public record UserRow(
        Long userId,
        String email,
        String passwordHash,
        String userName,
        String nickname,
        String profileImage,
        String postalCode,
        String roadAddress,
        String jibunAddress,
        String detailAddress,
        String roleCode,
        int roleLevel,
        String accountStatus
) {
}