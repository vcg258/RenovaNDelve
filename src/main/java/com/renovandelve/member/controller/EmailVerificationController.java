package com.renovandelve.member.controller;

import com.renovandelve.member.dto.request.EmailCodeSendRequest;
import com.renovandelve.member.dto.request.EmailCodeVerifyRequest;
import com.renovandelve.member.service.EmailVerificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 이메일 인증 (가입 화면과 내 정보의 이메일 변경에서 쓴다).
 * 코드 받기는 주소가 이미 쓰이고 있어도 같은 응답을 준다. 요청 제한은 AuthRateLimitFilter에서 IP 단위로 건다.
 */
@Tag(name = "이메일 인증", description = "가입·이메일 변경 전 인증 코드")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/auth/email-verification")
public class EmailVerificationController {
    private static final String SENT_MESSAGE = "인증 코드를 보냈습니다. 메일이 오지 않으면 스팸함을 확인하거나 잠시 뒤 다시 받아주세요.";

    private final EmailVerificationService emailVerificationService;

    /**
     * 이메일 인증을 요구하는지 알려준다. 메일을 보낼 수 없는 환경(로컬 개발)에서는 요구하지 않는다.
     *
     * @return required 여부
     */
    @Operation(summary = "이메일 인증 필요 여부")
    @GetMapping
    public ResponseEntity<Map<String, Boolean>> status() {
        return ResponseEntity.ok(Map.of("required", emailVerificationService.isRequired()));
    }

    /**
     * 인증 코드를 메일로 보낸다. 응답은 항상 같다.
     *
     * @param request 이메일
     * @return 안내 문구
     */
    @Operation(summary = "인증 코드 받기", description = "6자리 코드를 보냅니다. 이미 가입된 주소면 코드 대신 안내 메일이 갑니다. 응답은 항상 같습니다.")
    @PostMapping("/send")
    public ResponseEntity<Map<String, String>> send(@Valid @RequestBody EmailCodeSendRequest request) {
        emailVerificationService.sendCode(request.email());
        return ResponseEntity.ok(Map.of("message", SENT_MESSAGE));
    }

    /**
     * 코드를 확인하고 확인증을 돌려준다. 확인증은 가입·이메일 변경 요청의 emailProof로 보낸다.
     *
     * @param request 이메일, 코드
     * @return proof
     */
    @Operation(summary = "인증 코드 확인", description = "맞으면 확인증(30분 유효)을 돌려줍니다. 코드 하나에 다섯 번까지 틀릴 수 있습니다.")
    @PostMapping("/verify")
    public ResponseEntity<Map<String, String>> verify(@Valid @RequestBody EmailCodeVerifyRequest request) {
        return ResponseEntity.ok(Map.of("proof", emailVerificationService.verifyCode(request.email(), request.code())));
    }
}
