package com.renovandelve.auth.util;

import java.util.Map;

/**
 * JWT 클레임 구성 규칙.
 *
 * AccessToken과 RefreshToken은 같은 키로 서명되므로, 용도 구분(typ) 클레임이 없으면
 * 수명이 긴 RefreshToken(1일)을 Authorization 헤더에 넣어 AccessToken처럼 쓸 수 있다.
 * 발급 시 용도를 명시하고, 각 필터가 자기 용도의 토큰만 받도록 강제한다.
 */
public final class TokenClaims {
    public static final String MEMBER_ID = "memberId";
    public static final String LOGIN_ID = "loginId";
    public static final String ROLE = "role";
    public static final String TYPE = "typ";

    public static final String TYPE_ACCESS = "access";
    public static final String TYPE_REFRESH = "refresh";

    private TokenClaims() {
    }

    /**
     * AccessToken 클레임 (typ=access). 회원 PK를 함께 실어 요청마다 회원을 PK로 찾게 한다.
     *
     * @param memberId 회원 PK
     * @param loginId 로그인 아이디
     * @param role    권한
     * @return 클레임
     */
    public static Map<String, Object> access(Long memberId, String loginId, String role) {
        return Map.of(MEMBER_ID, memberId, LOGIN_ID, loginId, ROLE, role, TYPE, TYPE_ACCESS);
    }

    /**
     * RefreshToken 클레임 (typ=refresh).
     *
     * @param memberId 회원 PK
     * @param loginId 로그인 아이디
     * @param role    권한
     * @return 클레임
     */
    public static Map<String, Object> refresh(Long memberId, String loginId, String role) {
        return Map.of(MEMBER_ID, memberId, LOGIN_ID, loginId, ROLE, role, TYPE, TYPE_REFRESH);
    }

    /**
     * 회원 PK를 꺼낸다. JWT 라이브러리는 숫자를 Integer로 돌려줄 수 있어 Number로 받는다.
     *
     * @param claims 클레임
     * @return 회원 PK, 이 클레임이 없던 이전 토큰이면 null
     */
    public static Long memberId(Map<String, Object> claims) {
        return claims.get(MEMBER_ID) instanceof Number number ? number.longValue() : null;
    }

    /**
     * AccessToken 용도인지 확인한다. RefreshToken을 Bearer로 쓰는 것을 막는다.
     *
     * @param claims 클레임
     * @return access면 true
     */
    public static boolean isAccess(Map<String, Object> claims) {
        return TYPE_ACCESS.equals(claims.get(TYPE));
    }

    /**
     * RefreshToken 용도인지 확인한다.
     *
     * @param claims 클레임
     * @return refresh면 true
     */
    public static boolean isRefresh(Map<String, Object> claims) {
        return TYPE_REFRESH.equals(claims.get(TYPE));
    }
}
