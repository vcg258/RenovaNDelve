package com.renovandelve.global.config;

import com.renovandelve.global.redis.RateLimitService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 회원 단위 요청 제한: 기능별 한도에 더해 게임 행동 전체에 넉넉한 상한이 걸린다.
 */
class ApiRateLimitInterceptorTest {

    private final RateLimitService rateLimitService = mock(RateLimitService.class);
    private final ApiRateLimitInterceptor interceptor = new ApiRateLimitInterceptor(rateLimitService);

    @BeforeEach
    void login() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("hero01", null, List.of()));
        when(rateLimitService.retryAfterSeconds(anyString(), anyString(), anyInt(), any(), anyBoolean())).thenReturn(0L);
    }

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("전투 같은 게임 행동은 회원당 1분 상한 하나로 센다")
    void gameActionCountsTowardGeneralLimit() throws Exception {
        assertThat(post("/api/game/battle/skill", new MockHttpServletResponse())).isTrue();

        verify(rateLimitService).retryAfterSeconds("game:min", "hero01",
                ApiRateLimitInterceptor.GAME_ACTIONS_PER_MINUTE, Duration.ofMinutes(1), false);
    }

    @Test
    @DisplayName("다음 노드는 자기 한도와 게임 행동 상한을 둘 다 센다")
    void nextNodeCountsBoth() throws Exception {
        post("/api/game/next", new MockHttpServletResponse());

        verify(rateLimitService).retryAfterSeconds(eq("node:min"), eq("hero01"), anyInt(), any(), anyBoolean());
        verify(rateLimitService).retryAfterSeconds(eq("game:min"), eq("hero01"), anyInt(), any(), anyBoolean());
    }

    @Test
    @DisplayName("상한을 넘으면 429와 Retry-After를 돌려주고 컨트롤러로 보내지 않는다")
    void overLimitIs429() throws Exception {
        when(rateLimitService.retryAfterSeconds(eq("game:min"), anyString(), anyInt(), any(), anyBoolean())).thenReturn(12L);
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThat(post("/api/game/shop/buy", response)).isFalse();
        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getHeader("Retry-After")).isEqualTo("12");
    }

    @Test
    @DisplayName("안내자 질문에는 게임 행동 상한을 걸지 않는다")
    void guideIsNotAGameAction() throws Exception {
        post("/api/rag", new MockHttpServletResponse());

        verify(rateLimitService, never()).retryAfterSeconds(eq("game:min"), anyString(), anyInt(), any(), anyBoolean());
    }

    @Test
    @DisplayName("경로를 퍼센트 인코딩해도 같은 한도로 센다")
    void encodedPathCountsTheSame() throws Exception {
        post("/api/%72ag", new MockHttpServletResponse());
        post("/api/game/n%65xt", new MockHttpServletResponse());

        verify(rateLimitService).retryAfterSeconds(eq("guide:min"), eq("hero01"), anyInt(), any(), anyBoolean());
        verify(rateLimitService).retryAfterSeconds(eq("node:min"), eq("hero01"), anyInt(), any(), anyBoolean());
    }

    // 헬퍼 메서드

    private boolean post(String path, MockHttpServletResponse response) throws Exception {
        return interceptor.preHandle(new MockHttpServletRequest("POST", path), response, new Object());
    }
}
