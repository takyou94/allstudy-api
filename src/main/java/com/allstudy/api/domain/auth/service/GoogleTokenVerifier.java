package com.allstudy.api.domain.auth.service;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;

/**
 * Google OIDC ID Token 검증기 (개발/소규모 환경용 tokeninfo 방식, 추가 의존성 없음)
 * - 추후 실운영 트랙픽 증가 시, JWKS 로컬 서명 검증(GoogleIdTokenVerifier 등)으로 내부 구현만 교체하면 됩니다.
 **/
@Component
public class GoogleTokenVerifier {

    private static final Set<String> VALID_ISSUERS = Set.of(
            "https://accounts.google.com",
            "accounts.google.com"
    );

    private final String expectedClientId;
    private final RestClient restClient;

    /**
     * 설정 파일의 Google Client ID를 주입받고, 연결·응답 타임아웃(각 5초)이 적용된 Google OAuth 검증용
     * {@link RestClient}를 초기화합니다.
     */
    public GoogleTokenVerifier(@Value("${app.oauth.google-client-id:}") String googleClientId) {
        this.expectedClientId = googleClientId == null ? "" : googleClientId.trim();

        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();

        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(5));

        this.restClient = RestClient.builder()
                .baseUrl("https://oauth2.googleapis.com")
                .requestFactory(requestFactory)
                .build();
    }

    /**
     * 전달받은 Google ID Token을 Google
     * {@code /tokeninfo} 엔드포인트로 조회한 뒤 발급자(iss), 대상(aud), 이메일 인증 여부,
     * 만료 시간을 검증하여 사용자 정보를 반환합니다.
     */
    public VerifiedGoogleUser verify(String idToken) {
        if (expectedClientId.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "구글 로그인 설정(GOOGLE_CLIENT_ID)이 완료되지 않았습니다.");
        }

        TokenInfoResponse info;
        try {
            info = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/tokeninfo")
                            .queryParam("id_token", idToken)
                            .build())
                    .retrieve()
                    .body(TokenInfoResponse.class);
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "유효하지 않은 구글 인증 토큰입니다.");
        }

        if (info == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "구글 인증 정보를 확인할 수 없습니다.");
        }
        if (info.iss() == null || !VALID_ISSUERS.contains(info.iss())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "허용되지 않은 토큰 발급자입니다.");
        }
        if (!expectedClientId.equals(info.aud())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "구글 클라이언트 ID가 일치하지 않습니다.");
        }
        if (!"true".equalsIgnoreCase(info.emailVerified())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "이메일 인증이 완료된 구글 계정만 사용할 수 있습니다.");
        }
        if (isExpired(info.exp())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "만료된 구글 인증 토큰입니다.");
        }
        if (isBlank(info.sub()) || isBlank(info.email())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "구글 계정 필수 정보(sub/email)가 누락되었습니다.");
        }

        return new VerifiedGoogleUser(
                info.sub().trim(),
                info.email().trim(),
                blankToNull(info.name()),
                blankToNull(info.picture())
        );
    }

    /**
     * Unix Epoch 초 단위의 만료 시각 문자열을 파싱하여 현재 시각 기준으로 토큰이 만료되었는지 판별합니다.
     */
    private boolean isExpired(String expRaw) {
        if (isBlank(expRaw)) {
            return true;
        }
        try {
            long expEpochSeconds = Long.parseLong(expRaw.trim());
            return expEpochSeconds <= Instant.now().getEpochSecond();
        } catch (NumberFormatException ex) {
            return true;
        }
    }

    /**
     * 문자열이 {@code null}이거나 공백으로만 이루어져 있는지 확인합니다.
     */
    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /**
     * 비어 있는 문자열은 {@code null}로 정규화하고, 값이 존재하면 앞뒤 공백을 제거하여 반환합니다.
     */
    private String blankToNull(String value) {
        return isBlank(value) ? null : value.trim();
    }

    /**
     * Google {@code /tokeninfo} API의 JSON 응답 페이로드를 역직렬화하는 내부 레코드
     */
    private record TokenInfoResponse(
            String iss,
            String aud,
            String sub,
            String email,
            @JsonProperty("email_verified") String emailVerified,
            String exp,
            String name,
            String picture
    ) {
    }

    /**
     * 모든 보안 검증을 통과한 구글 계정의 핵심 식별 정보(고유 ID, 이메일, 이름, 프로필 이미지 URL)를 담는 결과 레코드
     */
    public record VerifiedGoogleUser(
            String sub,
            String email,
            String name,
            String picture
    ) {
    }
}
