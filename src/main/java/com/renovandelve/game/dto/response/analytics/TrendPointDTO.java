package com.renovandelve.game.dto.response.analytics;

import java.time.LocalDateTime;

/**
 * 이용자 추이 그래프의 한 구간 (한 시간 또는 하루).
 *
 * @param label         구간 이름 ("14시", "11-28")
 * @param start         구간 시작 시각
 * @param activeMembers 이 구간에 서비스를 쓴 회원 수 (중복 제외)
 * @param newMembers    이 구간에 가입한 회원 수
 * @param gamesStarted  이 구간에 시작한 원정 수
 * @param cleared       이 구간에 클리어로 끝난 원정 수
 * @param defeated      이 구간에 패배로 끝난 원정 수
 * @param abandoned     이 구간에 포기로 끝난 원정 수
 */
public record TrendPointDTO(String label, LocalDateTime start, long activeMembers, long newMembers,
                            long gamesStarted, long cleared, long defeated, long abandoned) {
}
