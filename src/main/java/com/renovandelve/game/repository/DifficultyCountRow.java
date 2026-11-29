package com.renovandelve.game.repository;

import com.renovandelve.game.domain.gamestateentity.Difficulty;

/**
 * 난이도별 원정 수.
 */
public interface DifficultyCountRow {
    Difficulty getDifficulty();
    Long getCount();
}
