package com.renovandelve.game.repository;

/**
 * 운영 통계: 아이템 하나가 끝난 원정에 몇 번 남아 있었는지 (최종 장비·스킬·유물 기준).
 */
public interface ItemPickRow {
    /** 아이템 ID (무기·갑옷·투구·스킬·유물 중 쿼리가 고른 것) */
    Long getItemId();
    /** 이 아이템을 가진 채 끝난 원정 수 */
    Long getGames();
    /** 그중 클리어한 원정 수 */
    Long getClears();
}
