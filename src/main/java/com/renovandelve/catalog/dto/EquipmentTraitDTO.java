package com.renovandelve.catalog.dto;

/** 장비의 특색 하나 (종류 특성 또는 영웅 장비의 고유 효과) */
public record EquipmentTraitDTO(
        String title,       // 이름 (예: 급소)
        String description, // 효과 설명. 수치는 서버의 실제 값이다
        boolean unique      // 영웅 장비의 고유 효과면 true
) {}
