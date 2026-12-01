package com.renovandelve.member.service;

import com.renovandelve.global.exception.BusinessException;
import com.renovandelve.global.exception.ErrorCode;
import com.renovandelve.global.mail.MailService;
import com.renovandelve.global.mail.MailTemplates;
import com.renovandelve.global.redis.RateLimitService;
import com.renovandelve.member.repository.MemberRepository;
import com.renovandelve.member.service.redis.EmailVerificationStore;
import com.renovandelve.member.service.redis.PasswordResetTokenStore;
import com.renovandelve.member.util.EmailNormalizer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * 가입·이메일 변경 때의 이메일 인증.
 *
 * 인증 없이 이메일을 받으면 남의 주소로 가입해 그 주소를 선점할 수 있고, 재설정 메일이 남에게 간다.
 * 흐름: 코드 받기 → 코드 확인(확인증 발급) → 가입·변경 요청에 확인증을 함께 보냄.
 *
 * 지키는 선:
 * - 코드 받기는 주소가 이미 쓰이고 있어도 같은 응답을 준다. 그 경우 코드 대신 "이미 가입된 주소" 안내 메일을 보낸다.
 *   그래서 가입 화면에서 이메일 사용 여부를 알아낼 수 있는 사람은 그 메일함의 주인뿐이다.
 * - SMTP가 설정되지 않은 환경(로컬 개발)에서는 인증을 요구하지 않는다. 보낼 수 없는 코드를 요구하면 가입 자체가 막힌다.
 */
@Slf4j
@Service
public class EmailVerificationService {
    /** 같은 주소로 보내는 인증 메일 수 제한 (남의 주소로 메일을 쏟아붓는 것 방지) */
    private static final int MAIL_LIMIT_PER_ADDRESS = 5;
    private static final Duration MAIL_LIMIT_WINDOW = Duration.ofHours(1);

    private final EmailVerificationStore store;
    private final MemberRepository memberRepository;
    private final MailService mailService;
    private final RateLimitService rateLimitService;
    private final String baseUrl;

    public EmailVerificationService(EmailVerificationStore store, MemberRepository memberRepository,
                                    MailService mailService, RateLimitService rateLimitService,
                                    @Value("${renovaNDelve.app.base-url:http://localhost:5173}") String baseUrl) {
        this.store = store;
        this.memberRepository = memberRepository;
        this.mailService = mailService;
        this.rateLimitService = rateLimitService;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
    }

    /**
     * 이메일 인증을 요구하는지. 메일을 보낼 수 있을 때만 요구한다.
     *
     * @return 요구하면 true
     */
    public boolean isRequired() {
        return mailService.isConfigured();
    }

    /**
     * 인증 코드를 보낸다. 값을 돌려주지 않고 예외도 내지 않는다 (응답이 주소마다 달라지면 안 된다).
     *
     * @param email 입력한 이메일
     */
    public void sendCode(String email) {
        try {
            String address = EmailNormalizer.normalize(email);
            if (address == null || !isRequired() || !mailAllowed(address)) return;

            if (memberRepository.existsByEmail(address)) {
                mailService.send(address, MailTemplates.emailAlreadyRegistered(baseUrl + "/recover"));
                return;
            }
            String code = store.issueCode(address);
            mailService.send(address, MailTemplates.verificationCode(code, EmailVerificationStore.CODE_TTL.toMinutes()));
        } catch (Exception e) {
            log.error("이메일 인증 코드 발송 처리 실패: {}", e.getMessage());
        }
    }

    /**
     * 코드를 확인하고 확인증을 내준다.
     *
     * @param email 입력한 이메일
     * @param code  메일로 받은 코드
     * @return 확인증 (가입·변경 요청에 함께 보낸다)
     * @throws BusinessException 코드가 틀렸거나 만료됐으면
     */
    public String verifyCode(String email, String code) {
        String address = EmailNormalizer.normalize(email);
        String proof = address == null ? null : store.verify(address, code);
        if (proof == null) {
            throw new BusinessException(ErrorCode.EMAIL_CODE_INVALID);
        }
        return proof;
    }

    /**
     * 이 주소를 인증했는지 확인한다. 인증을 요구하지 않는 환경이면 그냥 통과한다.
     *
     * @param address 정규화된 이메일 주소
     * @param proof   확인증
     * @throws BusinessException 인증하지 않았으면
     */
    public void requireVerified(String address, String proof) {
        if (!isRequired()) return;
        if (!store.matches(proof, address)) {
            throw new BusinessException(ErrorCode.EMAIL_NOT_VERIFIED);
        }
    }

    /**
     * 다 쓴 확인증을 지운다.
     *
     * @param proof 확인증
     */
    public void discard(String proof) {
        store.discard(proof);
    }

    /**
     * 같은 주소로 보내는 메일이 한도 안인지 확인한다. Redis 키에는 주소 대신 해시를 쓴다.
     *
     * @param address 받는 주소
     * @return 보내도 되면 true
     */
    private boolean mailAllowed(String address) {
        String subject = PasswordResetTokenStore.hashForKey(address);
        boolean allowed = rateLimitService.retryAfterSeconds("verify-mail", subject, MAIL_LIMIT_PER_ADDRESS, MAIL_LIMIT_WINDOW) == 0;
        if (!allowed) {
            log.warn("같은 주소로의 인증 메일 한도 초과 to={}", EmailNormalizer.mask(address));
        }
        return allowed;
    }
}
