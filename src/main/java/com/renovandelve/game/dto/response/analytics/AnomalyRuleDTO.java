package com.renovandelve.game.dto.response.analytics;

/**
 * 이상 행동 규칙 설명 (화면이 기준값을 직접 적지 않도록 서버가 내려준다).
 *
 * @param rule        규칙 코드
 * @param title       이름
 * @param description 기준
 * @param count       이번 기간에 걸린 건수
 */
public record AnomalyRuleDTO(String rule, String title, String description, long count) {
}
