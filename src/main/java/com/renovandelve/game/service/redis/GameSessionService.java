package com.renovandelve.game.service.redis;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.renovandelve.game.engine.GameSession;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

/**
 * 게임 노드 세션(전투 상태 등)의 Redis 저장소.
 */
@Service
@RequiredArgsConstructor
public class GameSessionService {
    private final ObjectMapper objectMapper;
    private final RedisTemplate<String, Object> redisTemplate;
    /** 끝난 원정의 세션을 남겨 두는 시간 (결과 화면과 회고용) */
    private static final long FINISHED_TTL_HOURS = 24L;

    /**
     * 게임 세션의 Redis 키.
     *
     * @param gameStateId 게임 ID
     * @return game:session:{게임 ID}
     */
    private String key(Long gameStateId) {
        return "game:session:" + gameStateId;
    }

    /**
     * 게임 세션을 저장한다. 끝난 원정만 24시간 뒤에 지워진다.
     * 진행 중인 세션이 만료되면 단계가 탐험으로 돌아가, 전투 도중에 기다리기만 해도 그 전투를 건너뛸 수 있다.
     * 진행 중인 원정은 회원마다 하나이고 끝나거나 포기하면 지우므로 쌓이지 않는다.
     *
     * @param session 게임 세션
     */
    public void save(GameSession session) {
        String key = key(session.getGameStateId());
        if (session.isFinished()) {
            redisTemplate.opsForValue().set(key, session, FINISHED_TTL_HOURS, TimeUnit.HOURS);
        } else {
            redisTemplate.opsForValue().set(key, session);
        }
    }

    /**
     * 게임 세션을 읽는다.
     *
     * @param gameStateId 게임 ID
     * @return 게임 세션, 없으면 null
     */
    public GameSession get(Long gameStateId) {
        Object value = redisTemplate.opsForValue().get(key(gameStateId));
        if (value == null) return null;
        return objectMapper.convertValue(value, GameSession.class);
    }

    /**
     * 세션이 없으면 EXPLORE 상태의 새 세션을 만들어 반환한다.
     * (Redis 유실 시에도 게임 진행이 막히지 않도록 하는 안전장치)
     * 여기서 저장하지 않는다. 잠금 없이 부르는 조회가 그 사이 시작된 전투를 빈 세션으로 덮어쓸 수 있다.
     *
     * @param gameStateId 게임 ID
     * @return 게임 세션
     */
    public GameSession getOrCreate(Long gameStateId) {
        GameSession session = get(gameStateId);
        if (session == null) {
            session = new GameSession();
            session.setGameStateId(gameStateId);
            session.setPhase(GameSession.PHASE_EXPLORE);
        }
        return session;
    }

    /**
     * 게임 세션을 지운다.
     *
     * @param gameStateId 게임 ID
     */
    public void delete(Long gameStateId) {
        redisTemplate.delete(key(gameStateId));
    }
}
