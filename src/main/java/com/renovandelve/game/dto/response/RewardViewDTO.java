package com.renovandelve.game.dto.response;

import com.renovandelve.catalog.dto.ConsumableDTO;
import com.renovandelve.catalog.dto.RelicDTO;
import com.renovandelve.game.dto.SkillInfoDTO;

import java.util.List;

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
        List<Long> uncollectedRelicIds  // 후보 중 도감에 없는 유물
) {
}
