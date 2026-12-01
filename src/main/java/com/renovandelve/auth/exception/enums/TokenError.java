package com.renovandelve.auth.exception.enums;

import lombok.Getter;

@Getter
public enum TokenError {
    UNACCEPT(401, "Token is null or too short"), // 토큰이 비어 있거나 너무 짧음
    BADTYPE(401, "Token type Bearer"), // 토큰타입이 Bearer가 아님
    MALFORM(403, "Malformed Token"), // 토큰 형식 자체가 잘못됨
    BADSIGN(403, "BadSignatured Token"), // 서명이 위조됨
    EXPIRED(403, "Expired Token"), // 토큰이 만료됨
    REPLACED(401, "SESSION_REPLACED"); // 다른 기기에서 로그인해 이 세션이 끝남 (프론트가 이 문구로 안내한다)

    private final int status;
    private final String msg;

    TokenError(int status, String msg) {
        this.status = status;
        this.msg = msg;
    }
}
