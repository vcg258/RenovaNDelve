package com.renovandelve.global.util;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.util.UrlPathHelper;

/**
 * 필터와 인터셉터가 요청 경로를 판단할 때 쓰는 경로.
 *
 * {@code getRequestURI()}는 퍼센트 인코딩을 풀지 않은 값이고, Spring MVC는 푼 경로로 컨트롤러를 찾는다.
 * 둘을 섞어 쓰면 필터가 본 경로와 실제로 실행되는 컨트롤러가 달라진다. 그래서 경로 비교는 모두 이 값으로 한다.
 */
public final class RequestPath {
    private static final UrlPathHelper PATH_HELPER = UrlPathHelper.defaultInstance;

    private RequestPath() {
    }

    /**
     * @param request 요청
     * @return 퍼센트 인코딩을 푼 경로 (컨텍스트 경로와 쿼리 제외)
     */
    public static String of(HttpServletRequest request) {
        return PATH_HELPER.getPathWithinApplication(request);
    }
}
