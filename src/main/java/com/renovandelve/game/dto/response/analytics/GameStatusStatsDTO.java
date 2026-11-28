package com.renovandelve.game.dto.response.analytics;

import java.util.List;

/**
 * 원정 상태와 난이도별 현황.
 *
 * @param range        기간
 * @param total        전 난이도 합계
 * @param difficulties 난이도별 (쉬움부터)
 */
public record GameStatusStatsDTO(String range, DifficultyStatsDTO total, List<DifficultyStatsDTO> difficulties) {
}
