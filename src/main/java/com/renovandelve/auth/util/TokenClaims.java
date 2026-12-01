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
    /** 로그인 세션 ID. 다른 기기에서 로그인하면 이전 세션의 토큰이 거부된다 */
    public static final String SESSION_ID = "sid";
    /** 로그인 상태 유지 여부 (RefreshToken에만). 재발급 때 쿠키 수명을 정한다 */
    public static final String REMEMBER = "rem";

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
     * @param sessionId 로그인 세션 ID
     * @return 클레임
     */
    public static Map<String, Object> access(Long memberId, String loginId, String role, String sessionId) {
        return Map.of(MEMBER_ID, memberId, LOGIN_ID, loginId, ROLE, role, TYPE, TYPE_ACCESS, SESSION_ID, sessionId);
    }

    /**
     * RefreshToken 클레임 (typ=refresh).
     *
     * @param memberId 회원 PK
     * @param loginId 로그인 아이디
     * @param role    권한
     * @param sessionId 로그인 세션 ID
     * @param remember  로그인 상태 유지 여부
     * @return 클레임
     */
    public static Map<String, Object> refresh(Long memberId, String loginId, String role,
                                              String sessionId, boolean remember) {
        return Map.of(MEMBER_ID, memberId, LOGIN_ID, loginId, ROLE, role, TYPE, TYPE_REFRESH,
                SESSION_ID, sessionId, REMEMBER, remember);
    }

    /**
     * 로그인 세션 ID를 꺼낸다.
     *
     * @param claims 클레임
     * @return 세션 ID, 이 클레임이 없던 이전 토큰이면 null
     */
    public static String sessionId(Map<String, Object> claims) {
        return claims.get(SESSION_ID) instanceof String value ? value : null;
    }

    /**
     * 로그인 상태 유지를 골랐는지 꺼낸다.
     *
     * @param claims RefreshToken 클레임
     * @return 골랐으면 true, 클레임이 없으면 false
     */
    public static boolean remember(Map<String, Object> claims) {
        return Boolean.TRUE.equals(claims.get(REMEMBER));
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
