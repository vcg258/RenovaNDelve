package com.renovandelve.catalog.dto;

import com.renovandelve.catalog.domain.Rarity;
import com.renovandelve.catalog.domain.weaponentity.Type;

import java.util.List;

public record WeaponDTO (
    Long weaponId, // 무기 고유 ID (PK)
    String name, // 무기명
    Type type, // 검 / 단검 / 둔기 / 스태프
    int atkBonus, // 추가 공격력 (단검 : 데미지 - , 둔기 : 데미지 +)
    List<EquipmentTraitDTO> traits, // 특색 (종류 특성, 고유 효과). 잠긴 항목이면 null
    String setNote, // 세트 설명 ("이름 세트 — 2개 효과, 3개 효과"). 세트가 없거나 잠긴 항목이면 null
    int scoreCost, // 스타딩 포인트 비용
    String description, // 무기 설명
    Rarity rarity // 등급 (COMMON / RARE / EPIC)
) {}
