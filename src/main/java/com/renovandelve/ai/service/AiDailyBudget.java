package com.renovandelve.ai.service;

import com.renovandelve.global.redis.RateLimitService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 서비스 전체의 하루 AI 호출 상한.
 *
 * 회원별 요청 제한은 한 사람의 폭주만 막는다. 계정이 여럿이면 각각 따로 세므로, 모두 합친 상한을 하나 더 둔다.
 * 노드 생성 한 번, 망령 장면 한 번, 안내자 질문 한 번, 런 회고 한 번을 각각 1로 센다
 * (노드 생성은 실제로 LLM을 3~5번 부르지만 비용의 단위로는 노드 하나로 본다).
 *
 * 상한을 넘으면 AI를 부르지 않고 각 기능의 폴백을 쓴다. 게임은 멈추지 않는다
 * (몬스터는 무작위, 서사는 기본 문장, 안내자는 쉬는 중 안내, 회고는 생략).
 * 게임 진행에 쓰는 호출은 회원별 몫도 함께 센다.
 * 창은 첫 호출부터 24시간이다(자정 기준이 아니다). 0 이하로 설정하면 상한을 두지 않는다.
 */
@Slf4j
@Service
public class AiDailyBudget {
    private static final String BUCKET = "ai:day";
    private static final String SUBJECT = "all";
    private static final String MEMBER_BUCKET = "ai:day:member";
    /** 한 회원이 하루에 쓸 수 있는 몫 (전체 상한의 1/5). 한 사람이 모두의 상한을 바닥내지 못하게 한다 */
    private static final int MEMBER_SHARE_DIVISOR = 5;
    private static final Duration WINDOW = Duration.ofDays(1);
    /** 상한 초과 경고 로그를 이 간격보다 자주 남기지 않는다 */
    private static final long WARN_INTERVAL_MILLIS = Duration.ofMinutes(10).toMillis();

    private final RateLimitService rateLimitService;
    private final int dailyLimit;
    private final AtomicLong lastWarnAt = new AtomicLong();

    public AiDailyBudget(RateLimitService rateLimitService,
                         @Value("${renovaNDelve.ai.daily-limit:3000}") int dailyLimit) {
        this.rateLimitService = rateLimitService;
        this.dailyLimit = dailyLimit;
    }

    /**
     * 회원의 몫과 전체 상한을 함께 확인하고 AI 호출 한 번을 쓴다. 회원 몫을 넘었으면 전체 상한은 세지 않는다.
     *
     * @param label    로그에 남길 호출 종류
     * @param memberId 회원 ID
     * @return 호출해도 되면 true
     */
    public boolean tryAcquire(String label, Long memberId) {
        if (dailyLimit <= 0) return true;
        int share = Math.max(1, dailyLimit / MEMBER_SHARE_DIVISOR);
        if (rateLimitService.retryAfterSeconds(MEMBER_BUCKET, String.valueOf(memberId), share, WINDOW) > 0) {
            log.debug("[AI 하루 상한] 회원 몫 {}회를 넘어 폴백을 씁니다. memberId={} 호출={}", share, memberId, label);
            return false;
        }
        return tryAcquire(label);
    }

    /**
     * AI 호출 한 번을 쓴다. 남아 있으면 true, 오늘 상한을 넘었으면 false.
     * Redis 장애로 셀 수 없으면 통과시킨다(게임 세션도 Redis에 있어 그때는 어차피 진행이 어렵다).
     *
     * @param label 로그에 남길 호출 종류
     * @return 호출해도 되면 true
     */
    public boolean tryAcquire(String label) {
        if (dailyLimit <= 0) return true;
        long retryAfter = rateLimitService.retryAfterSeconds(BUCKET, SUBJECT, dailyLimit, WINDOW);
        if (retryAfter == 0) return true;

        long now = System.currentTimeMillis();
        long last = lastWarnAt.get();
        if (now - last >= WARN_INTERVAL_MILLIS && lastWarnAt.compareAndSet(last, now)) {
            log.warn("[AI 하루 상한] {}회를 넘어 AI 대신 폴백을 씁니다. 호출={} 다시 열리기까지 {}초", dailyLimit, label, retryAfter);
        }
        return false;
    }
}
