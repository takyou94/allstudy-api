package com.allstudy.api.config;

import com.ulisesbocchio.jasyptspringboot.annotation.EnableEncryptableProperties;
import org.jasypt.encryption.StringEncryptor;
import org.jasypt.encryption.pbe.PooledPBEStringEncryptor;
import org.jasypt.encryption.pbe.config.SimpleStringPBEConfig;
import org.jasypt.iv.RandomIvGenerator;
import org.jasypt.salt.RandomSaltGenerator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableEncryptableProperties
public class JasyptConfig {

    @Bean("jasyptStringEncryptor")
    public StringEncryptor stringEncryptor(@Value("${JASYPT_ENCRYPTOR_PASSWORD}") String password) {
        PooledPBEStringEncryptor encryptor = new PooledPBEStringEncryptor();
        SimpleStringPBEConfig config = new SimpleStringPBEConfig();

        config.setPassword(password); // .env-dev에서 주입받을 마스터 비밀키
        config.setAlgorithm("PBEWITHHMACSHA512ANDAES_256"); // AES-256 알고리즘
        config.setKeyObtentionIterations("1000"); // 해싱 반복 횟수
        config.setPoolSize("1"); // 인스턴스 풀 크기
        config.setProviderName("SunJCE");
        config.setSaltGenerator(new RandomSaltGenerator()); // 무작위 솔트 생성기
        config.setIvGenerator(new RandomIvGenerator()); // AES-256 필수 초기화 벡터(IV) 생성기
        config.setStringOutputType("base64"); // 암호문 인코딩 방식

        encryptor.setConfig(config);
        return encryptor;
    }
}
