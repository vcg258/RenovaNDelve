package com.renovandelve.game.dto.response;

import java.util.List;

/**
 * 지금의 왕국 정세 (화면용).
 *
 * @param state       정세 (HEAVEN_RISING / ABYSS_WIDENING / HUMAN_RESOLVE / BALANCE)
 * @param title       정세 이름
 * @param description 설명
 * @param effects     새 원정에 걸리는 효과
 * @param heaven      천상 비율 (%)
 * @param abyss       마계 비율 (%)
 * @param human       인간 비율 (%)
 * @param players     지난 7일 동안 선택을 남긴 원정자 수
 * @param windowDays    집계 기간 (일)
 * @param dominantShare 한 세력이 정세를 쥐는 최소 비율 (%)
 * @param leadMargin    2위와 벌어져야 하는 차이 (%p)
 */
public record KingdomDTO(String state, String title, String description, List<String> effects,
                         int heaven, int abyss, int human, int players,
                         int windowDays, int dominantShare, int leadMargin) {
}
