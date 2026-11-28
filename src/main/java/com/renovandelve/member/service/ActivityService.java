package com.renovandelve.member.service;

import com.renovandelve.member.domain.MemberActivityEntity;
import com.renovandelve.member.repository.MemberActivityRepository;
import com.renovandelve.member.repository.MemberRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

/**
 * 이용자 추이를 위한 접속 시간대 기록.
 * 요청마다 DB에 쓰지 않도록 Redis에서 "이 회원의 이 시간대를 이미 남겼는지"를 먼저 보고, 처음일 때만 한 줄 저장한다.
 */
@Slf4j
@Service
public class ActivityService {
    /** 보관 기간. 처리방침의 접속 기록 보관 기간(3개월)에 맞춘다 */
    static final int RETENTION_DAYS = 90;
    private static final DateTimeFormatter HOUR_KEY = DateTimeFormatter.ofPattern("yyyyMMddHH");

    private final RedisTemplate<String, String> redisTemplate;
    private final MemberRepository memberRepository;
    private final MemberActivityRepository activityRepository;

    public ActivityService(@Qualifier("securityRedisTemplate") RedisTemplate<String, String> redisTemplate,
                           MemberRepository memberRepository, MemberActivityRepository activityRepository) {
        this.redisTemplate = redisTemplate;
        this.memberRepository = memberRepository;
        this.activityRepository = activityRepository;
    }

    /**
     * 로그인한 회원의 요청 하나를 이 시간대 활동으로 센다. 실패해도 요청 처리에는 영향을 주지 않는다.
     *
     * 트랜잭션을 걸지 않는다. 동시에 같은 시간대를 남기다 유니크 제약에 걸리면, 걸어 둔 트랜잭션이 롤백 전용이 되어
     * 예외를 잡아도 커밋 때 다시 터지기 때문이다. 저장소 호출마다 각자의 짧은 트랜잭션으로 끝낸다.
     *
     * @param loginId 인증된 회원의 로그인 아이디
     */
    public void touch(String loginId) {
        LocalDateTime hour = LocalDateTime.now().truncatedTo(ChronoUnit.HOURS);
        try {
            String key = "activity:" + hour.format(HOUR_KEY) + ":" + loginId;
            Boolean first = redisTemplate.opsForValue().setIfAbsent(key, "1", Duration.ofHours(2));
            if (!Boolean.TRUE.equals(first)) return;
            memberRepository.findByLoginId(loginId).ifPresent(member -> {
                if (!activityRepository.existsByMemberIdAndActiveHour(member.getMemberId(), hour)) {
                    activityRepository.save(MemberActivityEntity.record(member.getMemberId(), hour));
                }
            });
        } catch (DataIntegrityViolationException e) {
            // 같은 시간대를 다른 요청이 먼저 남겼다 (유니크 제약). 이미 기록돼 있으니 그대로 둔다
        } catch (Exception e) {
            log.debug("[이용자 추이] 접속 기록 생략: {}", e.getMessage());
        }
    }

    /**
     * 보관 기간이 지난 접속 기록을 지운다 (매일 04시 10분).
     */
    @Transactional
    @Scheduled(cron = "0 10 4 * * *")
    public void purgeExpired() {
        int deleted = activityRepository.deleteOlderThan(LocalDateTime.now().minusDays(RETENTION_DAYS));
        log.info("[이용자 추이] 보관 기간({}일) 경과 접속 기록 {}건 삭제", RETENTION_DAYS, deleted);
    }
}
