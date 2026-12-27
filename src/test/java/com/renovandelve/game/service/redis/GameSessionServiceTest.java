package com.renovandelve.game.service.redis;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.renovandelve.game.engine.GameSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

/**
 * 게임 세션의 보관 기간: 진행 중인 원정의 세션이 시간이 지나 사라지면 단계가 탐험으로 돌아가,
 * 보스전 도중에 기다리는 것만으로 보스를 건너뛸 수 있다.
 */
@ExtendWith(MockitoExtension.class)
class GameSessionServiceTest {
    private static final String KEY = "game:session:7";

    @Mock private RedisTemplate<String, Object> redisTemplate;
    @Mock private ValueOperations<String, Object> values;

    private GameSessionService service;

    @BeforeEach
    void setUp() {
        lenient().when(redisTemplate.opsForValue()).thenReturn(values);
        service = new GameSessionService(new ObjectMapper(), redisTemplate);
    }

    @Test
    @DisplayName("진행 중인 원정의 세션에는 만료 시간을 두지 않는다")
    void runningSessionDoesNotExpire() {
        GameSession session = session(GameSession.PHASE_BATTLE);

        service.save(session);

        verify(values).set(KEY, session);
        verifyNoMoreInteractions(values);
    }

    @Test
    @DisplayName("끝난 원정의 세션은 결과 화면을 볼 하루만 남긴다")
    void finishedSessionExpires() {
        for (String phase : new String[]{GameSession.PHASE_GAMEOVER, GameSession.PHASE_CLEAR}) {
            GameSession session = session(phase);

            service.save(session);

            verify(values).set(KEY, session, 24L, TimeUnit.HOURS);
        }
    }

    @Test
    @DisplayName("세션이 없을 때 읽기만 했다면 저장하지 않는다 (동시에 시작된 전투를 덮어쓰지 않도록)")
    void readingDoesNotWrite() {
        GameSession session = service.getOrCreate(7L);

        assertThat(session.getPhase()).isEqualTo(GameSession.PHASE_EXPLORE);
        assertThat(session.getGameStateId()).isEqualTo(7L);
        verify(values).get(KEY);
        verifyNoMoreInteractions(values);
    }

    // 헬퍼 메서드

    private GameSession session(String phase) {
        GameSession session = new GameSession();
        session.setGameStateId(7L);
        session.setPhase(phase);
        return session;
    }
}
