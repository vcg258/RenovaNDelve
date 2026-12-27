package com.renovandelve.game.dto.response;

/**
 * 인카운터 선택 처리 결과.
 */
public record EncounterOutcomeDTO(
        String text,
        StatusDTO status,
        String phase,
        String firstRelic // 이 선택으로 도감에 처음 등록한 유물 이름 (없으면 null)
) {
}
