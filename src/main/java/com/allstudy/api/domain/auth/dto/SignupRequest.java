package com.allstudy.api.domain.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SignupRequest(
        @NotBlank(message = "이메일을 입력해 주세요.")
        @Email(message = "올바른 이메일 형식이 아닙니다.")
        @Size(max = 150, message = "이메일은 150자 이하로 입력해 주세요.")
        String email,

        @NotBlank(message = "비밀번호를 입력해 주세요.")
        @Size(min = 8, max = 72, message = "비밀번호는 8자 이상 72자 이하로 입력해 주세요.")
        @Pattern(
                regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[!@#$%^&*()_+\\-=\\[\\]{};':\"\\\\|,.<>/?~`])[A-Za-z\\d!@#$%^&*()_+\\-=\\[\\]{};':\"\\\\|,.<>/?~`]{8,72}$",
                message = "비밀번호는 공백 없이 영문 대문자, 소문자, 숫자, 특수문자를 각각 1자 이상 포함해야 합니다."
        )
        String password,

        @NotBlank(message = "이름을 입력해 주세요.")
        @Size(min = 2, max = 50, message = "이름은 2자 이상 50자 이하로 입력해 주세요.")
        @Pattern(regexp = "^[가-힣a-zA-Z\\s]+$", message = "이름은 한글 또는 영문만 입력할 수 있습니다.")
        String userName,

        @NotBlank(message = "닉네임을 입력해 주세요.")
        @Size(min = 2, max = 50, message = "닉네임은 2자 이상 50자 이하로 입력해 주세요.")
        String nickname,

        @Pattern(regexp = "^$|^\\d{5}$", message = "우편번호는 5자리 숫자로 입력해 주세요.")
        String postalCode,

        @Size(max = 255, message = "도로명 주소는 255자 이하로 입력해 주세요.")
        String roadAddress,

        @Size(max = 255, message = "지번 주소는 255자 이하로 입력해 주세요.")
        String jibunAddress,

        @Size(max = 255, message = "상세 주소는 255자 이하로 입력해 주세요.")
        String detailAddress
) {
}