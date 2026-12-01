package com.renovandelve.auth.service.redis;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;

/**
 * 계정당 로그인 세션 하나 (동시 접속 차단).
 *
 * 로그인할 때마다 세션 ID를 새로 만들어 Redis에 두고, 그 세션에서 발급하는 토큰에 같은 ID(sid 클레임)를 싣는다.
 * 다른 기기에서 로그인하면 Redis의 세션 ID가 바뀌므로, 이전 기기의 토큰은 만료 전이라도 다음 요청에서 거부된다.
 * (RefreshToken만 계정당 하나로 두면 이전 기기의 AccessToken이 최대 30분 더 통한다)
 *
 * 재발급은 세션 ID를 그대로 이어받는다. 같은 브라우저의 여러 탭은 쿠키를 함께 쓰므로 한 세션이다.
 */
@Slf4j
@Service
public class LoginSessionService {
    private static final String KEY_PREFIX = "auth:session:";
    private static final int ID_BYTES = 16;

    /** 토큰의 세션 ID와 서버의 현재 세션을 비교한 결과 */
    public enum Check {
        /** 지금 세션이다 */
        CURRENT,
        /** 다른 기기에서 로그인해 세션이 바뀌었다 */
        REPLACED,
        /** 서버에 세션이 없다 (만료·로그아웃) */
        MISSING
    }

    private final RedisTemplate<String, String> redisTemplate;
    private final SecureRandom random = new SecureRandom();

    public LoginSessionService(@Qualifier("securityRedisTemplate") RedisTemplate<String, String> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * 새 세션을 연다. 이 계정의 이전 세션은 이 순간 끝난다.
     *
     * @param loginId 로그인 아이디
     * @param ttl     세션 유지 시간 (RefreshToken 수명과 같게)
     * @return 새 세션 ID
     */
    public String start(String loginId, Duration ttl) {
        byte[] bytes = new byte[ID_BYTES];
        random.nextBytes(bytes);
        String sessionId = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        redisTemplate.opsForValue().set(KEY_PREFIX + loginId, sessionId, ttl);
        return sessionId;
    }

    /**
     * 세션 유지 시간을 늘린다. RefreshToken을 새로 발급할 때 부른다.
     *
     * @param loginId   로그인 아이디
     * @param sessionId 이어받을 세션 ID
     * @param ttl       새 유지 시간
     */
    public void extend(String loginId, String sessionId, Duration ttl) {
        redisTemplate.opsForValue().set(KEY_PREFIX + loginId, sessionId, ttl);
    }

    /**
     * 토큰의 세션 ID가 지금 세션인지 본다.
     * Redis 장애 때는 통과시킨다 (토큰 폐기 확인과 같은 선택. 게임 세션도 Redis에 있어 대부분의 API는 어차피 실패한다).
     *
     * @param loginId   로그인 아이디
     * @param sessionId 토큰의 sid 클레임
     * @return 비교 결과
     */
    public Check check(String loginId, String sessionId) {
        if (loginId == null || sessionId == null) return Check.MISSING;
        try {
            String current = redisTemplate.opsForValue().get(KEY_PREFIX + loginId);
            if (current == null) return Check.MISSING;
            return current.equals(sessionId) ? Check.CURRENT : Check.REPLACED;
        } catch (Exception e) {
            log.warn("로그인 세션 확인 실패(통과 처리) 원인={}", e.getMessage());
            return Check.CURRENT;
        }
    }
}
