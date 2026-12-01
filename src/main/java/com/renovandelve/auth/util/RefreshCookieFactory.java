package com.renovandelve.auth.util;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * RefreshToken 쿠키 생성 규칙을 한 곳에서 관리한다.
 * (기존에는 로그인/재발급/로그아웃/OAuth 4곳에 secure(false)가 각각 하드코딩돼 있었다)
 *
 * - httpOnly: 스크립트에서 읽을 수 없음 (XSS 탈취 방지)
 * - SameSite=Strict: 타 사이트발 요청에 쿠키가 실리지 않음 (CSRF 방지)
 * - secure: HTTPS 전용 여부. 로컬 개발은 false, 운영(prod 프로파일)은 true
 * - path: 재발급/로그아웃에만 쓰이므로 /api/auth 로 한정해 불필요한 전송을 줄인다
 */
@Component
public class RefreshCookieFactory {
    public static final String NAME = "refreshToken";
    private static final String PATH = "/api/auth";

    private final boolean secure;

    public RefreshCookieFactory(@Value("${renovaNDelve.cookie.secure:false}") boolean secure) {
        this.secure = secure;
    }

    /**
     * RefreshToken 쿠키 헤더 값을 만든다 (httpOnly, SameSite=Strict, path=/api/auth, Secure는 설정값).
     *
     * @param refreshToken  토큰
     * @param maxAgeSeconds 유효 시간 (초)
     * @return Set-Cookie 헤더 값
     */
    public String issue(String refreshToken, long maxAgeSeconds) {
        return ResponseCookie.from(NAME, refreshToken)
                .httpOnly(true)
                .secure(secure)
                .path(PATH)
                .maxAge(maxAgeSeconds)
                .sameSite("Strict")
                .build()
                .toString();
    }

    /**
     * 브라우저를 닫으면 사라지는 RefreshToken 쿠키 (Max-Age 없음). 로그인 상태 유지를 고르지 않았을 때 쓴다.
     * 모바일 브라우저는 탭을 복원하면서 이 쿠키를 살려 두기도 한다.
     *
     * @param refreshToken 토큰
     * @return Set-Cookie 헤더 값
     */
    public String issueSession(String refreshToken) {
        return ResponseCookie.from(NAME, refreshToken)
                .httpOnly(true)
                .secure(secure)
                .path(PATH)
                .sameSite("Strict")
                .build()
                .toString();
    }

    /**
     * 로그인 상태 유지 여부에 따라 쿠키를 만든다.
     *
     * @param refreshToken  토큰
     * @param remember      로그인 상태 유지 여부
     * @param maxAgeSeconds 유지할 때의 유효 시간 (초)
     * @return Set-Cookie 헤더 값
     */
    public String issue(String refreshToken, boolean remember, long maxAgeSeconds) {
        return remember ? issue(refreshToken, maxAgeSeconds) : issueSession(refreshToken);
    }

    /**
     * RefreshToken 쿠키를 지우는 헤더 값 (빈 값, 유효 시간 0).
     *
     * @return Set-Cookie 헤더 값
     */
    public String expire() {
        return issue("", 0);
    }

    /**
     * 경로를 "/"로 발급하던 이전 버전 쿠키 제거용.
     * 경로가 다르면 다른 쿠키로 취급되므로, 로그아웃 시 구 쿠키도 함께 만료시킨다.
     */
    public String expireLegacy() {
        return ResponseCookie.from(NAME, "")
                .httpOnly(true).secure(secure).path("/").maxAge(0).sameSite("Strict")
                .build().toString();
    }
}
