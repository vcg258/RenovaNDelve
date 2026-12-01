package com.renovandelve.member.service.redis;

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
 * 이메일 인증 코드: 주소마다 하나, 다섯 번 틀리면 버림, 맞으면 그 주소에만 통하는 확인증.
 * Redis는 맵으로 흉내 낸다.
 */
class EmailVerificationStoreTest {

    private final Map<String, String> redis = new HashMap<>();
    private EmailVerificationStore store;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        RedisTemplate<String, String> redisTemplate = mock(RedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(values);
        when(values.get(anyString())).thenAnswer(call -> redis.get(call.<String>getArgument(0)));
        when(values.getAndDelete(anyString())).thenAnswer(call -> redis.remove(call.<String>getArgument(0)));
        when(values.increment(anyString())).thenAnswer(call -> {
            String key = call.getArgument(0);
            long next = Long.parseLong(redis.getOrDefault(key, "0")) + 1;
            redis.put(key, String.valueOf(next));
            return next;
        });
        when(redisTemplate.delete(anyString())).thenAnswer(call -> redis.remove(call.<String>getArgument(0)) != null);
        doAnswer(call -> redis.put(call.getArgument(0), call.getArgument(1)))
                .when(values).set(anyString(), anyString(), any(Duration.class));
        store = new EmailVerificationStore(redisTemplate);
    }

    @Test
    @DisplayName("맞는 코드는 한 번만 확인증으로 바뀌고, 확인증은 그 주소에만 통한다")
    void correctCodeGivesProofForThatAddressOnly() {
        String code = store.issueCode("hero@example.com");
        assertThat(code).matches("\\d{6}");

        String proof = store.verify("hero@example.com", code);
        assertThat(proof).isNotNull();
        assertThat(store.verify("hero@example.com", code)).isNull();   // 코드는 1회용
        assertThat(store.matches(proof, "hero@example.com")).isTrue();
        assertThat(store.matches(proof, "other@example.com")).isFalse();
        assertThat(redis.values()).noneMatch(value -> value.equals(code)); // 코드 원문을 두지 않는다

        store.discard(proof);
        assertThat(store.matches(proof, "hero@example.com")).isFalse();
    }

    @Test
    @DisplayName("다른 주소로 받은 코드로는 인증할 수 없다")
    void codeIsBoundToAddress() {
        String code = store.issueCode("hero@example.com");

        assertThat(store.verify("other@example.com", code)).isNull();
    }

    @Test
    @DisplayName("다섯 번 틀리면 코드가 버려져 맞는 코드도 통하지 않는다")
    void fiveWrongAttemptsDiscardCode() {
        String code = store.issueCode("hero@example.com");
        String wrong = code.equals("000000") ? "111111" : "000000";

        for (int i = 0; i < EmailVerificationStore.MAX_ATTEMPTS; i++) {
            assertThat(store.verify("hero@example.com", wrong)).isNull();
        }
        assertThat(store.verify("hero@example.com", code)).isNull();
    }

    @Test
    @DisplayName("네 번 틀려도 다섯 번째에 맞으면 통한다")
    void fourWrongAttemptsStillAllowCorrectCode() {
        String code = store.issueCode("hero@example.com");
        String wrong = code.equals("000000") ? "111111" : "000000";

        for (int i = 0; i < EmailVerificationStore.MAX_ATTEMPTS - 1; i++) {
            store.verify("hero@example.com", wrong);
        }
        assertThat(store.verify("hero@example.com", code)).isNotNull();
    }

    @Test
    @DisplayName("코드를 다시 받으면 이전 코드는 죽는다")
    void reissueReplacesCode() {
        String first = store.issueCode("hero@example.com");
        String second;
        do {
            second = store.issueCode("hero@example.com");
        } while (second.equals(first));

        assertThat(store.verify("hero@example.com", first)).isNull();
        assertThat(store.verify("hero@example.com", second)).isNotNull();
    }
}
