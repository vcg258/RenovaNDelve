package com.renovandelve.game.dto.response.analytics;

import java.time.LocalDateTime;

/**
 * 살펴볼 만한 행동 한 건. 판정이 아니라 운영자가 확인할 후보다.
 *
 * @param rule     걸린 규칙 (BURST / ABANDON_LOOP / FAST_CLEAR / OUTLIER)
 * @param memberId 회원 ID
 * @param nickname 표시 이름
 * @param loginId  로그인 아이디
 * @param detail   무엇이 이상한지 한 줄
 * @param at       관련 시각 (원정 종료, 해당 날짜 등)
 */
public record AnomalyDTO(String rule, Long memberId, String nickname, String loginId, String detail, LocalDateTime at) {
}
