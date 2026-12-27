package com.renovandelve.ai.service;

import com.renovandelve.global.redis.RateLimitService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 서비스 전체의 하루 AI 상한: 모든 회원이 같은 수를 나눠 쓰고, 넘으면 false.
 */
class AiDailyBudgetTest {

    private final RateLimitService rateLimitService = mock(RateLimitService.class);

    @Test
    @DisplayName("모든 호출이 회원과 무관한 하나의 하루 창을 나눠 쓴다")
    void sharedDailyWindow() {
        when(rateLimitService.retryAfterSeconds(anyString(), anyString(), anyInt(), any())).thenReturn(0L);

        assertThat(new AiDailyBudget(rateLimitService, 3000).tryAcquire("노드 생성")).isTrue();
        verify(rateLimitService).retryAfterSeconds("ai:day", "all", 3000, Duration.ofDays(1));
    }

    @Test
    @DisplayName("상한을 넘으면 false")
    void exhausted() {
        when(rateLimitService.retryAfterSeconds(anyString(), anyString(), anyInt(), any())).thenReturn(3600L);

        AiDailyBudget budget = new AiDailyBudget(rateLimitService, 3000);
        assertThat(budget.tryAcquire("안내자")).isFalse();
        assertThat(budget.tryAcquire("안내자")).isFalse();
    }

    @Test
    @DisplayName("한 회원은 전체의 5분의 1까지만 쓴다. 넘으면 모두의 몫은 건드리지 않고 false")
    void memberShare() {
        when(rateLimitService.retryAfterSeconds("ai:day:member", "7", 600, Duration.ofDays(1))).thenReturn(3600L);

        assertThat(new AiDailyBudget(rateLimitService, 3000).tryAcquire("노드 생성", 7L)).isFalse();
        verify(rateLimitService, never()).retryAfterSeconds(eq("ai:day"), anyString(), anyInt(), any());
    }

    @Test
    @DisplayName("회원 몫이 남아 있으면 전체 상한을 이어서 센다")
    void memberShareThenGlobal() {
        when(rateLimitService.retryAfterSeconds(anyString(), anyString(), anyInt(), any())).thenReturn(0L);

        assertThat(new AiDailyBudget(rateLimitService, 3000).tryAcquire("노드 생성", 7L)).isTrue();
        verify(rateLimitService).retryAfterSeconds("ai:day", "all", 3000, Duration.ofDays(1));
    }

    @Test
    @DisplayName("0 이하로 설정하면 세지 않고 항상 허용한다")
    void disabled() {
        assertThat(new AiDailyBudget(rateLimitService, 0).tryAcquire("노드 생성")).isTrue();
        verify(rateLimitService, never()).retryAfterSeconds(anyString(), anyString(), anyInt(), eq(Duration.ofDays(1)));
    }
}
