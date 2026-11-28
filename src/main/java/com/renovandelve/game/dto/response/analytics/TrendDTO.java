package com.renovandelve.game.dto.response.analytics;

import java.util.List;

/**
 * 기간별 이용자 추이.
 *
 * @param range         TODAY(오늘, 시간 단위) / WEEK(7일) / MONTH(30일)
 * @param activeMembers 기간 전체의 이용 회원 수 (중복 제외)
 * @param newMembers    기간 전체의 가입 수
 * @param gamesStarted  기간 전체에 시작한 원정 수
 * @param points        구간별 값
 */
public record TrendDTO(String range, long activeMembers, long newMembers, long gamesStarted, List<TrendPointDTO> points) {
}
