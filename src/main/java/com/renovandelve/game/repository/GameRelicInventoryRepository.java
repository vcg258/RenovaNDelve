package com.renovandelve.game.repository;

import com.renovandelve.game.domain.GameRelicInventoryEntity;
import com.renovandelve.game.domain.gamestateentity.Difficulty;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;


public interface GameRelicInventoryRepository extends JpaRepository<GameRelicInventoryEntity, Long> {
    // 현재 가지고 있는 유물 조회

    /** 운영 통계: 끝난 원정의 보유 유물별 원정 수와 클리어 수 */
    @Query("SELECT r.relic.relicId AS itemId, COUNT(DISTINCT g.gameStateId) AS games, "
            + "COUNT(DISTINCT CASE WHEN g.result = 'CLEAR' THEN g.gameStateId END) AS clears "
            + "FROM GameRelicInventoryEntity r JOIN r.gameState g "
            + "WHERE g.result IN ('CLEAR', 'DEFEAT') AND g.updatedAt >= :since AND g.difficulty IN :difficulties "
            + "GROUP BY r.relic.relicId")
    List<ItemPickRow> countRelicPicks(@Param("since") LocalDateTime since, @Param("difficulties") Collection<Difficulty> difficulties);
}
