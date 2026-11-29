package com.renovandelve.game.dto.response.analytics;

import java.util.List;

/**
 * 이상 행동 지표.
 *
 * @param range 기간
 * @param rules 규칙별 기준과 건수
 * @param items 걸린 행동 (최근 순, 최대 100건)
 */
public record AnomalyReportDTO(String range, List<AnomalyRuleDTO> rules, List<AnomalyDTO> items) {
}
