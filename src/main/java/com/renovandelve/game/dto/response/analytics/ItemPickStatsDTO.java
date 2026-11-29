package com.renovandelve.game.dto.response.analytics;

import java.util.List;

/**
 * 아이템 선택률 표.
 *
 * @param range      기간
 * @param difficulty 난이도 (전체면 ALL)
 * @param games      끝난 원정 수 (클리어 + 패배, 선택률의 분모)
 * @param clearRate  전체 클리어율 (%), 아이템별 클리어율과 비교하는 기준선
 * @param weapons    무기
 * @param armors     갑옷
 * @param helmets    투구
 * @param skills     스킬 (기본 공격 제외)
 * @param relics     유물
 */
public record ItemPickStatsDTO(String range, String difficulty, long games, double clearRate,
                               List<ItemPickDTO> weapons, List<ItemPickDTO> armors, List<ItemPickDTO> helmets,
                               List<ItemPickDTO> skills, List<ItemPickDTO> relics) {
}
