package com.renovandelve.game.dto.response.analytics;

/**
 * 난이도 하나의 원정 현황.
 *
 * @param difficulty 난이도 (EASY / NORMAL / HARD / HELL, 전체 합계는 TOTAL)
 * @param started    기간 안에 새로 시작한 원정 수
 * @param playing    지금 진행 중인 원정 수
 * @param cleared    클리어로 끝난 수
 * @param defeated   패배로 끝난 수
 * @param abandoned  포기로 끝난 수
 * @param clearRate  클리어 / (클리어 + 패배), 끝난 원정이 없으면 0 (%)
 */
public record DifficultyStatsDTO(String difficulty, long started, long playing, long cleared, long defeated,
                                 long abandoned, double clearRate) {
}
