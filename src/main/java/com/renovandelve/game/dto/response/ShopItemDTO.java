package com.renovandelve.game.dto.response;

import com.renovandelve.catalog.domain.Rarity;
import com.renovandelve.catalog.dto.EquipmentTraitDTO;

import java.util.List;

/**
 * 상점 진열 아이템. 장비는 지금 착용 중인 것과 비교할 수 있게 보너스 두 값을 함께 보낸다.
 */
public record ShopItemDTO(
        String itemType,   // WEAPON / ARMOR / HELMET / SKILL / RELIC / CONSUMABLE
        Long itemId,
        String name,
        String description,
        int price,
        boolean sold,
        Integer bonus,        // 장비의 능력치 보너스 (장비가 아니면 null)
        Integer currentBonus, // 지금 착용 중인 같은 부위 장비의 보너스 (장비가 아니면 null, 맨손이면 0)
        List<EquipmentTraitDTO> traits,        // 장비의 특색 (장비가 아니면 null)
        List<EquipmentTraitDTO> currentTraits, // 지금 착용 중인 같은 부위 장비의 특색 (장비가 아니면 null, 비어 있으면 빈 목록)
        Rarity rarity,        // 등급 (소모품은 null)
        boolean uncollected,  // 도감에 없는 장비·스킬·유물 (소모품은 항상 false)
        String setNote,             // 장비의 세트 설명 (세트가 없으면 null)
        List<String> synergyGains,  // 사면 새로 켜지는 스킬·유물 조합과 장비 세트 효과 ("이름 — 설명")
        List<String> synergyLosses  // 장비를 바꾸면 꺼지는 세트 효과
) {
}
