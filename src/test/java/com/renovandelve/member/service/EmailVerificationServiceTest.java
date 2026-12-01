package com.renovandelve.member.service;

import com.renovandelve.global.exception.BusinessException;
import com.renovandelve.global.mail.MailContent;
import com.renovandelve.global.mail.MailService;
import com.renovandelve.global.redis.RateLimitService;
import com.renovandelve.member.repository.MemberRepository;
import com.renovandelve.member.service.redis.EmailVerificationStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 이메일 인증: 이미 쓰이는 주소에는 코드 대신 안내 메일, 메일을 못 보내는 환경에서는 요구하지 않음.
 */
class EmailVerificationServiceTest {

    private final EmailVerificationStore store = mock(EmailVerificationStore.class);
    private final MemberRepository memberRepository = mock(MemberRepository.class);
    private final MailService mailService = mock(MailService.class);
    private final RateLimitService rateLimitService = mock(RateLimitService.class);
    private EmailVerificationService service;

    @BeforeEach
    void setUp() {
        when(mailService.isConfigured()).thenReturn(true);
        when(rateLimitService.retryAfterSeconds(anyString(), anyString(), anyInt(), any())).thenReturn(0L);
        service = new EmailVerificationService(store, memberRepository, mailService, rateLimitService, "https://game.test/");
    }

    @Test
    @DisplayName("새 주소에는 정규화한 주소로 6자리 코드를 보낸다")
    void sendsCodeToNewAddress() {
        when(store.issueCode("hero@example.com")).thenReturn("123456");

        service.sendCode("  Hero@Example.com ");

        ArgumentCaptor<MailContent> mail = ArgumentCaptor.forClass(MailContent.class);
        verify(mailService).send(eq("hero@example.com"), mail.capture());
        assertThat(mail.getValue().text()).contains("123456");
        assertThat(mail.getValue().html()).contains("123456");
    }

    @Test
    @DisplayName("이미 쓰이는 주소에는 코드를 만들지 않고 안내 메일만 보낸다")
    void takenAddressGetsNoticeInsteadOfCode() {
        when(memberRepository.existsByEmail("hero@example.com")).thenReturn(true);

        service.sendCode("hero@example.com");

        verify(store, never()).issueCode(anyString());
        ArgumentCaptor<MailContent> mail = ArgumentCaptor.forClass(MailContent.class);
        verify(mailService).send(eq("hero@example.com"), mail.capture());
        assertThat(mail.getValue().text()).contains("이미").contains("https://game.test/recover");
    }

    @Test
    @DisplayName("같은 주소의 메일 한도를 넘기면 보내지 않는다 (예외도 내지 않는다)")
    void respectsPerAddressLimit() {
        when(rateLimitService.retryAfterSeconds(anyString(), anyString(), anyInt(), any())).thenReturn(60L);

        assertThatCode(() -> service.sendCode("hero@example.com")).doesNotThrowAnyException();
        verify(mailService, never()).send(anyString(), any());
    }

    @Test
    @DisplayName("코드가 틀리면 오류, 맞으면 확인증을 돌려준다")
    void verifyCode() {
        when(store.verify("hero@example.com", "123456")).thenReturn("proof");

        assertThat(service.verifyCode("Hero@example.com", "123456")).isEqualTo("proof");
        assertThatThrownBy(() -> service.verifyCode("hero@example.com", "000000"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("인증 코드");
    }

    @Test
    @DisplayName("확인증이 없거나 다른 주소의 것이면 거부하고, 메일을 못 보내는 환경에서는 묻지 않는다")
    void requireVerified() {
        when(store.matches("proof", "hero@example.com")).thenReturn(true);

        assertThatCode(() -> service.requireVerified("hero@example.com", "proof")).doesNotThrowAnyException();
        assertThatThrownBy(() -> service.requireVerified("other@example.com", "proof"))
                .isInstanceOf(BusinessException.class);

        when(mailService.isConfigured()).thenReturn(false);
        assertThatCode(() -> service.requireVerified("other@example.com", null)).doesNotThrowAnyException();
        service.sendCode("hero@example.com");
        verify(mailService, never()).send(anyString(), any());
    }
}
