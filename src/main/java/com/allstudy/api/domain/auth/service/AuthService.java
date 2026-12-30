package com.allstudy.api.domain.auth.service;

import com.allstudy.api.common.crypto.PiiCryptoService;
import com.allstudy.api.common.util.MaskingUtil;
import com.allstudy.api.domain.auth.dto.*;
import com.allstudy.api.domain.auth.repository.AuthRepository;
import com.allstudy.api.security.JwtTokenProvider;
import com.allstudy.api.security.LoginUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.allstudy.api.domain.auth.dto.GoogleLoginRequest;
import com.allstudy.api.domain.auth.service.GoogleTokenVerifier.VerifiedGoogleUser;

import java.util.Locale;


/**
 * 회원 가입, 로컬 로그인 인증, 내 정보 조회 등 인증 도메인의 핵심 비즈니스 로직을 처리하는 서비스입니다.
 * <p>
 * 주요 역할 및 처리 정책은 다음과 같습니다:
 * <ul>
 *   <li>이메일 정규화(공백 제거 및 소문자 변환)와 중복 검증 후 신규 로컬 회원 등록
 *       ({@link #signup(SignupRequest)})</li>
 *   <li>계정 상태({@code ACTIVE}), 소셜 전용 계정 여부, 비밀번호 일치 검증 후 JWT 액세스 토큰 발급
 *       ({@link #login(LoginRequest)})</li>
 *   <li>인증된 사용자 식별자 기준 프로필 상세 정보 조회
 *       ({@link #getMe(Long)})</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class AuthService {

    private final AuthRepository authRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final PiiCryptoService piiCryptoService;
    private final GoogleTokenVerifier googleTokenVerifier;

    /**
     * 신규 로컬 회원을 등록하고 생성된 사용자 프로필 정보를 반환합니다.
     * <p>
     * 이메일은 소문자로 정규화되며, 닉네임과 선택 주소 필드는 앞뒤 공백을 제거하여 저장합니다.
     *
     * @param request 회원 가입 요청 데이터 (이메일, 비밀번호, 닉네임, 선택 주소 정보)
     * @return 저장된 신규 회원의 프로필 응답 DTO
     * @throws ResponseStatusException 이미 가입된 이메일인 경우 ({@code 409 CONFLICT}),
     *                                 또는 저장 직후 회원 조회에 실패한 경우 ({@code 500 INTERNAL_SERVER_ERROR})
     */
    @Transactional
    public UserProfileResponse signup(SignupRequest request) {
        String email = normalizeEmail(request.email());
        String userName = normalizeName(request.userName());
        String nickname = request.nickname().trim();

        if (userName.length() < 2) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "이름은 공백을 제외하고 2자 이상 입력해 주세요.");
        }

        if (authRepository.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 가입된 이메일입니다.");
        }

        String passwordHash = passwordEncoder.encode(request.password());
        String encryptedUserName = piiCryptoService.encrypt(userName);

        Long userId = authRepository.insertLocalUser(
                email,
                passwordHash,
                encryptedUserName,
                nickname,
                blankToNull(request.postalCode()),
                blankToNull(request.roadAddress()),
                blankToNull(request.jibunAddress()),
                blankToNull(request.detailAddress())
        );

        UserRow saved = authRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "가입 정보 조회에 실패했습니다."));

        return toProfile(saved);
    }


    /**
     * 이메일과 비밀번호를 검증하여 로컬 로그인을 처리하고 JWT 액세스 토큰을 발급합니다.
     * <p>
     * 인증 성공 시 마지막 로그인 시각({@code last_login_at})을 현재 시각으로 갱신합니다.
     *
     * @param request 로그인 요청 데이터 (이메일, 평문 비밀번호)
     * @return 발급된 액세스 토큰, 만료 시간(ms), 사용자 프로필을 포함한 인증 응답 DTO
     * @throws ResponseStatusException 계정이 비활성 상태인 경우 ({@code 403 FORBIDDEN}),
     *                                 존재하지 않는 이메일·소셜 전용 계정·비밀번호 불일치인 경우 ({@code 401 UNAUTHORIZED})
     */
    @Transactional
    public AuthResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());

        UserRow user = authRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 올바르지 않습니다."));

        if (!"ACTIVE".equals(user.accountStatus())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "사용이 제한되거나 탈퇴한 계정입니다.");
        }

        if (user.passwordHash() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "구글 로그인으로 가입된 계정입니다. 구글 로그인을 이용해 주세요.");
        }

        if (!passwordEncoder.matches(request.password(), user.passwordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 올바르지 않습니다.");
        }

        authRepository.updateLastLoginAt(user.userId());

        LoginUser loginUser = new LoginUser(
                user.userId(), user.email(), user.nickname(), user.roleCode(), user.roleLevel()
        );
        String accessToken = jwtTokenProvider.createAccessToken(loginUser);

        return new AuthResponse(accessToken, jwtTokenProvider.getAccessExpirationMs(), toProfile(user));
    }


    /**
     * 사용자 고유 ID를 기준으로 현재 로그인한 회원의 프로필 정보를 조회합니다.
     *
     * @param userId 조회할 사용자 고유 ID
     * @return 사용자 프로필 응답 DTO
     * @throws ResponseStatusException 해당 ID의 사용자가 존재하지 않는 경우 ({@code 404 NOT_FOUND})
     */
    @Transactional(readOnly = true)
    public UserProfileResponse getMe(Long userId) {
        UserRow user = authRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "사용자 정보를 찾을 수 없습니다."));
        return toProfile(user);
    }

    /**
     * 이메일 문자열의 앞뒤 공백을 제거하고 일관된 소문자 형식으로 정규화합니다.
     *
     * @param email 원본 이메일 문자열
     * @return 정규화된 이메일 문자열
     */
    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * 이름 문자열의 앞뒤 공백 제거
     * @param name 원본 이름 문자열
     **/
    private String normalizeName(String name) {
        return name.trim().replaceAll("\\s+", " ");
    }

    /**
     * 문자열이 {@code null}이거나 공백만으로 이루어진 경우
     * {@code null}로 변환하고, 그 외에는 앞뒤 공백을 제거합니다.
     *
     * @param value 입력 문자열
     * @return 공백이 제거된 문자열 또는 {@code null}
     */
    private String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * 데이터베이스 조회 결과({@link UserRow})를 외부 응답용 프로필 DTO
     * ({@link UserProfileResponse})로 변환합니다.
     *
     * @param row 사용자 조회 행 객체
     * @return 비밀번호 해시 등 민감 정보가 제외된 사용자 프로필 응답 DTO
     */
    private UserProfileResponse toProfile(UserRow row) {
        String decryptedName = piiCryptoService.decrypt(row.userName());

        return new UserProfileResponse(
                row.userId(),
                row.email(),
                MaskingUtil.maskName(decryptedName),
                row.nickname(),
                row.profileImage(),
                row.postalCode(),
                row.roadAddress(),
                row.jibunAddress(),
                row.detailAddress(),
                row.roleCode(),
                row.roleLevel()
        );
    }

    /******************************************************
     * 구글 OAuth 계정 연동
     *****************************************************/
    /** 구글 로그인: ID Token 검증 -> 기존 연동 조회 / 이메일 자동 연동 / 신규 가입 -> JWT 발급 */
    @Transactional
    public AuthResponse loginWithGoogle(GoogleLoginRequest request) {
        VerifiedGoogleUser googleUser = googleTokenVerifier.verify(request.idToken());
        String email = normalizeEmail(googleUser.email());

        UserRow user = authRepository.findByOAuth("GOOGLE", googleUser.sub())
                .map(linked -> {
                    ensureActive(linked);
                    authRepository.updateLastLoginAt(linked.userId());
                    return linked;
                })
                .orElseGet(() -> findAndLinkOrCreateGoogleUser(email, googleUser));

        LoginUser loginUser = new LoginUser(
                user.userId(),
                user.email(),
                user.nickname(),
                user.roleCode(),
                user.roleLevel()
        );

        String accessToken = jwtTokenProvider.createAccessToken(loginUser);

        return new AuthResponse(accessToken, jwtTokenProvider.getAccessExpirationMs(), toProfile(user));
    }

    private UserRow findAndLinkOrCreateGoogleUser(String email, VerifiedGoogleUser googleUser) {
        return authRepository.findByEmail(email)
                .map(existing -> {
                    ensureActive(existing);
                    authRepository.insertOAuthAccount(existing.userId(), "GOOGLE", googleUser.sub());
                    authRepository.updateLastLoginAt(existing.userId());
                    return existing;
                })
                .orElseGet(() -> {
                    String nickname = resolveGoogleNickname(googleUser.name(), email);
                    String plainUserName = googleUser.name() == null ? null : truncateCodePoints(normalizeName(googleUser.name()), 50);
                    String encryptedUserName = piiCryptoService.encrypt(plainUserName);
                    String profileImage = googleUser.picture() == null ? null : truncateCodePoints(googleUser.picture(), 500);

                    Long userId = authRepository.insertGoogleUser(email, encryptedUserName, nickname, profileImage);
                    authRepository.insertOAuthAccount(userId, "GOOGLE", googleUser.sub());

                    return authRepository.findById(userId)
                            .orElseThrow(() -> new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "구글 가입 정보 조회에 실패했습니다."));
                });
    }

    private void ensureActive(UserRow user) {
        if (!"ACTIVE".equals(user.accountStatus())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "사용이 제한되거나 탈퇴한 계정입니다.");
        }
    }

    private String resolveGoogleNickname(String name, String email) {
        String base = (name != null && !name.isBlank()) ? normalizeName(name) : email.split("@")[0];
        return truncateCodePoints(base, 50);
    }

    private String truncateCodePoints(String value, int maxLength) {
        int[] codePoints = value.codePoints().toArray();
        if (codePoints.length <= maxLength) {
            return value;
        }
        return new String(codePoints, 0, maxLength);
    }
}