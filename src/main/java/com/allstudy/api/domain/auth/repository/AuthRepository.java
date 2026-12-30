package com.allstudy.api.domain.auth.repository;

import com.allstudy.api.domain.auth.dto.UserRow;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Types;
import java.util.Optional;

/**
 * 인증 및 회원 가입과 관련된 사용자 데이터 영속성을 처리하는 리포지토리입니다.
 * <p>
 * Spring의 {@link JdbcClient}를 기반으로 {@code allstudy.users} 및 {@code allstudy.roles} 테이블에
 * 접근하며, 주요 기능은 다음과 같습니다:
 * <ul>
 *   <li>이메일 중복 여부 확인 ({@link #existsByEmail(String)})</li>
 *   <li>로컬 신규 회원 등록 및 주소 정보 저장 ({@link #insertLocalUser})</li>
 *   <li>이메일 또는 사용자 ID 기준 회원 상세 및 권한 레벨 조회 ({@link #findByEmail(String)}, {@link #findById(Long)})</li>
 *   <li>로그인 성공 시 최종 접속 일시 갱신 ({@link #updateLastLoginAt(Long)})</li>
 * </ul>
 */
@Repository
@RequiredArgsConstructor
public class AuthRepository {

    private final JdbcClient jdbcClient;

    /**
     * 입력된 이메일이 이미 가입되어 있는지 중복 여부를 확인합니다.
     *
     * @param email 중복 확인할 사용자 이메일
     * @return 이미 존재하는 이메일이면 {@code true}, 사용 가능하면 {@code false}
     */
    public boolean existsByEmail(String email) {
        Integer count = jdbcClient.sql("""
                        SELECT COUNT(*)
                          FROM allstudy.users
                         WHERE email = :email
                        """)
                .param("email", email)
                .query(Integer.class)
                .single();
        return count != null && count > 0;
    }

    /**
     * 로컬 일반 회원을 신규 등록하고 생성된 사용자 식별자({@code user_id})를 반환합니다.
     * <p>
     * 초기 권한은 {@code ROLE_USER}, 계정 상태는 {@code ACTIVE}로 자동 설정되며,
     * 주소 관련 필드는 {@code null} 값을 허용하도록 {@link Types#VARCHAR}로 바인딩됩니다.
     *
     * @param email         로그인에 사용할 이메일
     * @param passwordHash  암호화된 비밀번호 해시 문자열
     * @param userName      사용자의 이름
     * @param nickname      사용자 닉네임
     * @param postalCode    우편번호 (선택, nullable)
     * @param roadAddress   도로명 주소 (선택, nullable)
     * @param jibunAddress  지번 주소 (선택, nullable)
     * @param detailAddress 상세 주소 (선택, nullable)
     * @return 생성된 회원의 고유 ID ({@code user_id})
     */
    public Long insertLocalUser(
            String email,
            String passwordHash,
            String userName,
            String nickname,
            String postalCode,
            String roadAddress,
            String jibunAddress,
            String detailAddress
    ) {
        return jdbcClient.sql("""
                        INSERT INTO allstudy.users (
                            email, password_hash, user_name, nickname,
                            postal_code, road_address, jibun_address, detail_address,
                            role_code, account_status
                        ) VALUES (
                            :email, :passwordHash, :userName, :nickname,
                            :postalCode, :roadAddress, :jibunAddress, :detailAddress,
                            'ROLE_USER', 'ACTIVE'
                        )
                        RETURNING user_id
                        """)
                .param("email", email)
                .param("passwordHash", passwordHash)
                .param("userName", userName, Types.VARCHAR)
                .param("nickname", nickname)
                .param("postalCode", postalCode, Types.VARCHAR)
                .param("roadAddress", roadAddress, Types.VARCHAR)
                .param("jibunAddress", jibunAddress, Types.VARCHAR)
                .param("detailAddress", detailAddress, Types.VARCHAR)
                .query(Long.class)
                .single();
    }

    /**
     * 이메일을 기준으로 사용자 기본 정보와 권한 레벨({@code role_level})을 함께 조회합니다.
     *
     * @param email 조회할 사용자 이메일
     * @return 조회된 사용자 정보를 담은 {@link Optional} (존재하지 않으면 {@link Optional#empty()})
     */
    public Optional<UserRow> findByEmail(String email) {
        return jdbcClient.sql("""
                        SELECT u.user_id,
                               u.email,
                               u.password_hash,
                               u.user_name,
                               u.nickname,
                               u.profile_image,
                               u.postal_code,
                               u.road_address,
                               u.jibun_address,
                               u.detail_address,
                               u.role_code,
                               r.role_level,
                               u.account_status
                          FROM allstudy.users u
                          JOIN allstudy.roles r
                            ON r.role_code = u.role_code
                         WHERE u.email = :email
                        """)
                .param("email", email)
                .query(UserRow.class)
                .optional();
    }

    /**
     * 사용자 고유 ID({@code user_id})를 기준으로 사용자 기본 정보와 권한 레벨
     * ({@code role_level})을 함께 조회합니다.
     *
     * @param userId 조회할 사용자 고유 ID
     * @return 조회된 사용자 정보를 담은 {@link Optional} (존재하지 않으면 {@link Optional#empty()})
     */
    public Optional<UserRow> findById(Long userId) {
        return jdbcClient.sql("""
                        SELECT u.user_id,
                               u.email,
                               u.password_hash,
                               u.user_name,
                               u.nickname,
                               u.profile_image,
                               u.postal_code,
                               u.road_address,
                               u.jibun_address,
                               u.detail_address,
                               u.role_code,
                               r.role_level,
                               u.account_status
                          FROM allstudy.users u
                          JOIN allstudy.roles r
                            ON r.role_code = u.role_code
                         WHERE u.user_id = :userId
                        """)
                .param("userId", userId)
                .query(UserRow.class)
                .optional();
    }

    /**
     * 사용자의 마지막 로그인 시각({@code last_login_at})과
     * 수정 시각({@code updated_at})을 현재 DB 시각으로 갱신합니다.
     *
     * @param userId 로그인 정보를 갱신할 사용자 고유 ID
     */
    public void updateLastLoginAt(Long userId) {
        jdbcClient.sql("""
                        UPDATE allstudy.users
                           SET last_login_at = NOW(),
                               updated_at    = NOW()
                         WHERE user_id = :userId
                        """)
                .param("userId", userId)
                .update();
    }

    /******************************************************
     * 구글 OAuth 계정 연동
     *****************************************************/
    /**
     * 소셜 로그인 제공자({@code provider})와 고유 사용자 식별자({@code providerUserId})로 연동된 회원 정보 및 권한 레벨을 조회합니다.
     */
    public Optional<UserRow> findByOAuth(String provider, String providerUserId) {
        return jdbcClient.sql("""
                        SELECT u.user_id,
                               u.email,
                               u.password_hash,
                               u.user_name,
                               u.nickname,
                               u.profile_image,
                               u.postal_code,
                               u.road_address,
                               u.jibun_address,
                               u.detail_address,
                               u.role_code,
                               r.role_level,
                               u.account_status
                          FROM allstudy.user_oauth_accounts oa
                          JOIN allstudy.users u
                            ON u.user_id = oa.user_id
                          JOIN allstudy.roles r
                            ON r.role_code = u.role_code
                         WHERE oa.provider = :provider
                           AND oa.provider_user_id = :providerUserId
                        """)
                .param("provider", provider)
                .param("providerUserId", providerUserId)
                .query(UserRow.class)
                .optional();
    }

    /**
     * 최초 구글 로그인 시 비밀번호 없이 일반 회원({@code ROLE_USER}) 계정을 신규 생성하고 발급된 {@code user_id}를 반환합니다.
     */
    public Long insertGoogleUser(String email, String encryptedUserName, String nickname, String profileImage) {
        return jdbcClient.sql("""
                        INSERT INTO allstudy.users (
                            email, password_hash, user_name, nickname, profile_image,
                            role_code, account_status, last_login_at
                        ) VALUES (
                            :email, NULL, :userName, :nickname, :profileImage,
                            'ROLE_USER', 'ACTIVE', NOW()
                        )
                        RETURNING user_id
                        """)
                .param("email", email)
                .param("userName", encryptedUserName, Types.VARCHAR)
                .param("nickname", nickname)
                .param("profileImage", profileImage, Types.VARCHAR)
                .query(Long.class)
                .single();
    }

    /**
     * 회원 ID({@code userId})와 외부 소셜 계정 식별자를 매핑하여 저장하며, 이미 연동된 계정일 경우 중복 삽입을 무시합니다.
     */
    public void insertOAuthAccount(Long userId, String provider, String providerUserId) {
        jdbcClient.sql("""
                        INSERT INTO allstudy.user_oauth_accounts (
                            user_id, provider, provider_user_id
                        ) VALUES (
                            :userId, :provider, :providerUserId
                        )
                        ON CONFLICT (provider, provider_user_id) DO NOTHING
                        """)
                .param("userId", userId)
                .param("provider", provider)
                .param("providerUserId", providerUserId)
                .update();
    }
}