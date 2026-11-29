package com.renovandelve.auth.util;

import org.springframework.security.core.AuthenticatedPrincipal;

/**
 * AccessToken으로 인증된 회원. 토큰의 memberId(PK)를 들고 있어 서비스가 회원을 PK로 찾는다.
 *
 * getName()은 로그인 아이디라서 요청 제한·대화 기억처럼 이름을 키로 쓰는 곳은 그대로 동작한다.
 *
 * @param memberId 회원 PK
 * @param loginId  로그인 아이디
 */
public record LoginMember(Long memberId, String loginId) implements AuthenticatedPrincipal {

    @Override
    public String getName() {
        return loginId;
    }
}
