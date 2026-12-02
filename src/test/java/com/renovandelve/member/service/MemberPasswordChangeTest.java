package com.renovandelve.member.service;

import com.renovandelve.auth.service.redis.SecurityTokenService;
import com.renovandelve.auth.service.redis.TokenRevocationService;
import com.renovandelve.collection.mapper.CollectionMapper;
import com.renovandelve.game.repository.GameStateRepository;
import com.renovandelve.game.service.redis.GameSessionService;
import com.renovandelve.global.exception.BusinessException;
import com.renovandelve.member.domain.MemberEntity;
import com.renovandelve.member.dto.request.PasswordChangeRequest;
import com.renovandelve.member.mapper.MemberMapperImpl;
import com.renovandelve.member.repository.MemberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 비밀번호 변경: 바꾸면 모든 기기의 로그인이 바로 끊긴다 (RefreshToken 삭제 + 발급된 AccessToken 폐기).
 */
class MemberPasswordChangeTest {

    private final MemberRepository memberRepository = mock(MemberRepository.class);
    private final SecurityTokenService securityTokenService = mock(SecurityTokenService.class);
    private final TokenRevocationService tokenRevocationService = mock(TokenRevocationService.class);
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private MemberServiceImpl memberService;
    private MemberEntity member;

    @BeforeEach
    void setUp() {
        memberService = new MemberServiceImpl(memberRepository,
                mock(GameStateRepository.class), mock(GameSessionService.class), securityTokenService,
                tokenRevocationService, passwordEncoder, mock(PersonalDataService.class),
                mock(CollectionMapper.class), new MemberMapperImpl(), mock(EmailVerificationService.class));
        member = MemberEntity.builder().memberId(7L).loginId("hero01")
                .passwordHash(passwordEncoder.encode("oldPass123")).build();
        when(memberRepository.findById(7L)).thenReturn(Optional.of(member));
        when(memberRepository.save(any(MemberEntity.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    @DisplayName("바꾸면 RefreshToken을 지우고 이미 발급된 AccessToken도 폐기한다")
    void changeEndsEverySession() {
        memberService.changePassword(member, new PasswordChangeRequest("oldPass123", "newPass456"));

        assertThat(passwordEncoder.matches("newPass456", member.getPasswordHash())).isTrue();
        verify(securityTokenService).logout("hero01");
        verify(tokenRevocationService).revoke("hero01");
    }

    @Test
    @DisplayName("현재 비밀번호가 틀리면 아무 세션도 건드리지 않는다")
    void wrongCurrentPasswordKeepsSessions() {
        assertThatThrownBy(() -> memberService.changePassword(member, new PasswordChangeRequest("wrong123", "newPass456")))
                .isInstanceOf(BusinessException.class);

        verify(securityTokenService, never()).logout(anyString());
        verify(tokenRevocationService, never()).revoke(anyString());
    }
}
