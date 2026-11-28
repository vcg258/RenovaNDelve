package com.renovandelve.game.repository;

import com.renovandelve.game.domain.gamestateentity.Difficulty;

import java.time.LocalDateTime;

/**
 * 운영 통계용 원정 한 건 (엔티티 전체를 읽지 않고 집계에 필요한 열만).
 */
public interface GameStatRow {
    Long getGameStateId();
    Long getMemberId();
    Difficulty getDifficulty();
    /** CLEAR / DEFEAT / ABANDON, 진행 중이면 null */
    String getResult();
    Boolean getIsActive();
    LocalDateTime getCreatedAt();
    LocalDateTime getUpdatedAt();
    int getScore();
    int getGold();
}
