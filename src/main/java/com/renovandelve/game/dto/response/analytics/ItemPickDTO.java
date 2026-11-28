package com.renovandelve.game.dto.response.analytics;

/**
 * 아이템 하나의 선택률과 클리어율. 끝난 원정(클리어·패배)의 최종 장비·스킬·유물 기준이다.
 *
 * @param id        아이템 ID
 * @param name      이름
 * @param rarity    등급
 * @param picks     이 아이템을 가진 채 끝난 원정 수
 * @param pickRate  picks / 끝난 원정 수 (%)
 * @param clearRate 이 아이템을 가진 원정 중 클리어 비율 (%), 표본이 없으면 0
 */
public record ItemPickDTO(Long id, String name, String rarity, long picks, double pickRate, double clearRate) {
}
