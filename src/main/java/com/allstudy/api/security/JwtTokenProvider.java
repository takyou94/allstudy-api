package com.allstudy.api.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * JWT Access Token의 생성
 *  - 서명 검증 및 사용자 클레임 파싱을 담당하는 인증 유틸리티 컴포넌트
 */
@Component
public class JwtTokenProvider {

    private final SecretKey secretKey;
    private final long accessExpirationMs;

    /**
     * 설정 파일의 시크릿 키와 만료 시간을 주입받아 HMAC-SHA 서명 키를 초기화합니다.
     */
    public JwtTokenProvider(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.access-expiration-ms:3600000}") long accessExpirationMs
    ) {
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            throw new IllegalArgumentException("JWT_SECRET은 HS256 보안을 위해 최소 32바이트 이상이어야 합니다.");
        }
        this.secretKey = Keys.hmacShaKeyFor(keyBytes);
        this.accessExpirationMs = accessExpirationMs;
    }

    /**
     * 인증된 {@link LoginUser} 정보를 기반으로 서명된 JWT Access Token 문자열을 발급합니다.
     */
    public String createAccessToken(LoginUser user) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + accessExpirationMs);

        return Jwts.builder()
                .subject(String.valueOf(user.userId()))
                .claim("email", user.email())
                .claim("nickname", user.nickname())
                .claim("roleCode", user.roleCode())
                .claim("roleLevel", user.roleLevel())
                .issuedAt(now)
                .expiration(expiry)
                .signWith(secretKey)
                .compact();
    }

    /**
     * 전달받은 JWT 토큰의 서명과 만료 여부를 검증하고 페이로드를 {@link LoginUser} 객체로 복원합니다.
     * (유효하지 않으면 {@code null} 반환)
     */
    public LoginUser parseToken(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(secretKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            Long userId = Long.parseLong(claims.getSubject());
            String email = claims.get("email", String.class);
            String nickname = claims.get("nickname", String.class);
            String roleCode = claims.get("roleCode", String.class);
            int roleLevel = claims.get("roleLevel", Number.class).intValue();

            return new LoginUser(userId, email, nickname, roleCode, roleLevel);
        } catch (JwtException | IllegalArgumentException | NullPointerException ex) {
            return null;
        }
    }

    /**
     * 설정된 Access Token의 유효 기간(밀리초)을 반환합니다.
     */
    public long getAccessExpirationMs() {
        return accessExpirationMs;
    }
}