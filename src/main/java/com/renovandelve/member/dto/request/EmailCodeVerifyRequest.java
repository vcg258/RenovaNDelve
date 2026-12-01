package com.renovandelve.member.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 이메일 인증 코드 확인.
 */
public record EmailCodeVerifyRequest(

        @NotBlank(message = "이메일을 입력해주세요.")
        @Email(message = "이메일 형식이 올바르지 않습니다.")
        @Size(max = 254, message = "이메일이 너무 깁니다.")
        String email,

        @NotBlank(message = "인증 코드를 입력해주세요.")
        @Pattern(regexp = "^\\s*\\d{6}\\s*$", message = "인증 코드는 숫자 6자리입니다.")
        String code
) {
}
