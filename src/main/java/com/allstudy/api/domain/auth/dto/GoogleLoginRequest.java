package com.allstudy.api.domain.auth.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 구글 로그인 요청 DTO (NextAuth가 전달하는 Google OIDC id_token)
 */
public record GoogleLoginRequest(
        @NotBlank(message = "구글 인증 토큰이 필요합니다.")
        String idToken
) {
}