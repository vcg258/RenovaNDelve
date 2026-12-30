package com.renovandelve.game.dto.response;

import com.renovandelve.catalog.dto.ConsumableDTO;
import com.renovandelve.catalog.dto.RelicDTO;
import com.renovandelve.game.dto.SkillInfoDTO;

import java.util.List;
import java.util.Map;

/**
 * 전투 승리 보상. exp / gold는 즉시 적용되며, 아이템은 하나만 선택 가능.
 */
public record RewardViewDTO(
        int exp,
        int gold,
        List<SkillInfoDTO> skills,
        List<RelicDTO> relics,
        List<ConsumableDTO> consumables,
        List<Long> uncollectedSkillIds, // 후보 중 도감에 없는 스킬 (미획득 표시)
        List<Long> uncollectedRelicIds, // 후보 중 도감에 없는 유물
        Map<Long, List<String>> skillSynergyGains, // 스킬 ID -> 배우면 새로 켜지는 조합 ("이름 — 설명")
        Map<Long, List<String>> relicSynergyGains  // 유물 ID -> 얻으면 새로 켜지는 조합
) {
}
