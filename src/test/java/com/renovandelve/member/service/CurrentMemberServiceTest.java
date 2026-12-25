package com.renovandelve.member.service;

import com.renovandelve.auth.util.LoginMember;
import com.renovandelve.global.exception.BusinessException;
import com.renovandelve.member.domain.MemberEntity;
import com.renovandelve.member.repository.MemberRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 현재 회원은 토큰의 memberId(PK)로 찾는다. 로그인 아이디로 다시 찾지 않는다.
 */
@ExtendWith(MockitoExtension.class)
class CurrentMemberServiceTest {

    @Mock private MemberRepository memberRepository;
    @InjectMocks private CurrentMemberService service;

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("토큰의 회원 PK로 찾는다")
    void findsByPrimaryKey() {
        MemberEntity member = mock(MemberEntity.class);
        when(memberRepository.findById(5L)).thenReturn(Optional.of(member));
        authenticate(new LoginMember(5L, "tester"));

        assertThat(service.getCurrentMember()).isSameAs(member);
        verify(memberRepository, never()).findByLoginId(anyString());
    }

    @Test
    @DisplayName("LoginMember가 아닌 인증 정보는 로그인이 필요하다고 거부한다")
    void rejectsOtherPrincipal() {
        authenticate("tester");

        assertThatThrownBy(service::getCurrentMember).isInstanceOf(BusinessException.class);
    }

    // 헬퍼 메서드

    private void authenticate(Object principal) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }
}
