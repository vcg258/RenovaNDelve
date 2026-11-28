package com.renovandelve.global.config;

import com.renovandelve.member.service.ActivityService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 로그인한 회원의 API 요청을 이용자 추이(시간대별 활동)로 센다. 요청은 막지 않는다.
 */
@Component
@RequiredArgsConstructor
public class ActivityInterceptor implements HandlerInterceptor {
    private final ActivityService activityService;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken) && authentication.getName() != null) {
            try {
                activityService.touch(authentication.getName());
            } catch (RuntimeException ignored) {
                // 통계 기록이 실패해도 요청은 그대로 처리한다
            }
        }
        return true;
    }
}
