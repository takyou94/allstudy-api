package com.allstudy.api.security;

/**
 * JWT 검증을 통과한 현재 사용자 정보 (@AuthenticationPrincipal로 주입)
 */
public record LoginUser(
        Long userId,
        String email,
        String nickname,
        String roleCode,
        int roleLevel
) {
}