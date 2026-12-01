package com.renovandelve.auth.service.redis;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 계정당 로그인 세션 하나: 새로 로그인하면 이전 세션은 바뀐 것으로 판정된다. Redis는 맵으로 흉내 낸다.
 */
class LoginSessionServiceTest {

    private final Map<String, String> redis = new HashMap<>();
    private ValueOperations<String, String> values;
    private LoginSessionService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        RedisTemplate<String, String> redisTemplate = mock(RedisTemplate.class);
        values = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(values);
        when(values.get(anyString())).thenAnswer(call -> redis.get(call.<String>getArgument(0)));
        doAnswer(call -> redis.put(call.getArgument(0), call.getArgument(1)))
                .when(values).set(anyString(), anyString(), any(Duration.class));
        service = new LoginSessionService(redisTemplate);
    }

    @Test
    @DisplayName("다른 기기에서 다시 로그인하면 이전 세션은 REPLACED, 새 세션은 CURRENT")
    void newLoginReplacesOldSession() {
        String first = service.start("hero01", Duration.ofDays(1));
        assertThat(service.check("hero01", first)).isEqualTo(LoginSessionService.Check.CURRENT);

        String second = service.start("hero01", Duration.ofDays(1));

        assertThat(second).isNotEqualTo(first);
        assertThat(service.check("hero01", first)).isEqualTo(LoginSessionService.Check.REPLACED);
        assertThat(service.check("hero01", second)).isEqualTo(LoginSessionService.Check.CURRENT);
    }

    @Test
    @DisplayName("세션이 없거나 토큰에 세션 ID가 없으면 MISSING")
    void missingSession() {
        assertThat(service.check("hero01", "sid")).isEqualTo(LoginSessionService.Check.MISSING);
        service.start("hero01", Duration.ofDays(1));
        assertThat(service.check("hero01", null)).isEqualTo(LoginSessionService.Check.MISSING);
    }

    @Test
    @DisplayName("다른 계정의 세션과는 섞이지 않는다")
    void sessionsArePerAccount() {
        String hero = service.start("hero01", Duration.ofDays(1));
        service.start("mage02", Duration.ofDays(1));

        assertThat(service.check("hero01", hero)).isEqualTo(LoginSessionService.Check.CURRENT);
        assertThat(service.check("mage02", hero)).isEqualTo(LoginSessionService.Check.REPLACED);
    }

    @Test
    @DisplayName("Redis 장애 때는 통과시킨다 (토큰 폐기 확인과 같은 선택)")
    void redisFailureFailsOpen() {
        when(values.get(anyString())).thenThrow(new IllegalStateException("redis down"));

        assertThat(service.check("hero01", "sid")).isEqualTo(LoginSessionService.Check.CURRENT);
    }
}
