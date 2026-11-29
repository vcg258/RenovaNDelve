package com.renovandelve.member.repository;

import java.time.LocalDateTime;

/**
 * 접속 기록 한 건 (회원, 시간대). 추이 그래프에서 구간별 고유 회원 수를 센다.
 */
public interface MemberActivityRow {
    Long getMemberId();
    LocalDateTime getActiveHour();
}
