package com.renovandelve.catalog.dto;

import com.renovandelve.catalog.domain.Rarity;
import com.renovandelve.catalog.domain.helmetentity.Type;

import java.util.List;

public record HelmetDTO (
    Long helmetId, // 투구 고유 ID
    String name, // 투구 명
    Type type, // 가죽모자 / 천 / 판금 / 가면
    int hpBonus, // 추가 체력
    List<EquipmentTraitDTO> traits, // 특색 (종류 특성, 고유 효과). 잠긴 항목이면 null
    String setNote, // 세트 설명 ("이름 세트 — 2개 효과, 3개 효과"). 세트가 없거나 잠긴 항목이면 null
    int scoreCost, // 스타팅 포인트 비용
    String description, // 투구 설명
    Rarity rarity // 등급 (COMMON / RARE / EPIC)
) {}
