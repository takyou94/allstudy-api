package com.allstudy.api.common.crypto;

import org.jasypt.encryption.StringEncryptor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/**
 * DB 개인정보(PII) 컬럼 양방향 암·복호화 서비스
 * - JasyptConfig의 AES-256(PBEWITHHMACSHA512ANDAES_256) 빈을 사용합니다.
 * - 암호문 앞에 버전 접두어("v1:")를 붙여 기존 평문 데이터와의 호환 및 추후 키 교체를 지원합니다.
 */
@Component
public class PiiCryptoService {

    private static final String PREFIX = "v1:";

    private final StringEncryptor stringEncryptor;

    public PiiCryptoService(@Qualifier("jasyptStringEncryptor") StringEncryptor stringEncryptor) {
        this.stringEncryptor = stringEncryptor;
    }

    /** 평문 -> "v1:<암호문>" (null/빈 문자열은 그대로 반환, 이미 암호화된 값은 중복 암호화 방지) */
    public String encrypt(String plainText) {
        if (plainText == null || plainText.isBlank()) {
            return null;
        }
        if (plainText.startsWith(PREFIX)) {
            return plainText;
        }
        return PREFIX + stringEncryptor.encrypt(plainText);
    }

    /** "v1:<암호문>" -> 평문 (접두어가 없는 기존 평문 데이터는 그대로 반환) */
    public String decrypt(String storedValue) {
        if (storedValue == null || storedValue.isBlank()) {
            return null;
        }
        if (!storedValue.startsWith(PREFIX)) {
            return storedValue;
        }
        return stringEncryptor.decrypt(storedValue.substring(PREFIX.length()));
    }
}