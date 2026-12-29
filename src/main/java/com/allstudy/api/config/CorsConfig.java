package com.allstudy.api.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

/**
 * Spring Security와 연동되는 전역 CORS 설정
 * - 설계 규칙에 따라 GET, POST(및 브라우저 사전 점검용 OPTIONS) 메서드만 명시적으로 허용합니다.
 * - 허용 출처는 환경변수 CORS_ALLOWED_ORGINS(콤마 구분)로 주입받아 로컬/운영 환경을 분리합니다.
 **/
@Configuration
public class CorsConfig {

    @Value("${app.cors.allowed-orgins:http://localhost:3000}")
    private String allowedOrigins;

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();

        // 콤마 구분된 허용 도메인 파싱(예: "http://localhost:3000, https://allstudy.example.com")
        List<String> origins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();

        config.setAllowedOrigins(origins);

        // GET/POST 전용 규칙 (OPTIONS는 브라우저 CORS 사전 검사에 필수)
        config.setAllowedMethods(List.of("GET", "POST", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Requested-With"));
        config.setExposedHeaders(List.of("Content-Disposition"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
