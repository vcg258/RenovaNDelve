package com.renovandelve.game.repository;

import com.renovandelve.game.domain.GameEquipmentEntity;
import com.renovandelve.game.domain.gamestateentity.Difficulty;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * 원정의 착용 장비. 운영 통계의 장비 선택률(끝난 원정의 최종 장비 기준)을 센다.
 */
public interface GameEquipmentRepository extends JpaRepository<GameEquipmentEntity, Long> {

    @Query("SELECT e.weapon.weaponId AS itemId, COUNT(DISTINCT g.gameStateId) AS games, "
            + "COUNT(DISTINCT CASE WHEN g.result = 'CLEAR' THEN g.gameStateId END) AS clears "
            + "FROM GameEquipmentEntity e JOIN e.gameState g "
            + "WHERE g.result IN ('CLEAR', 'DEFEAT') AND g.updatedAt >= :since AND g.difficulty IN :difficulties "
            + "AND e.weapon IS NOT NULL GROUP BY e.weapon.weaponId")
    List<ItemPickRow> countWeaponPicks(@Param("since") LocalDateTime since, @Param("difficulties") Collection<Difficulty> difficulties);

    @Query("SELECT e.armor.armorId AS itemId, COUNT(DISTINCT g.gameStateId) AS games, "
            + "COUNT(DISTINCT CASE WHEN g.result = 'CLEAR' THEN g.gameStateId END) AS clears "
            + "FROM GameEquipmentEntity e JOIN e.gameState g "
            + "WHERE g.result IN ('CLEAR', 'DEFEAT') AND g.updatedAt >= :since AND g.difficulty IN :difficulties "
            + "AND e.armor IS NOT NULL GROUP BY e.armor.armorId")
    List<ItemPickRow> countArmorPicks(@Param("since") LocalDateTime since, @Param("difficulties") Collection<Difficulty> difficulties);

    @Query("SELECT e.helmet.helmetId AS itemId, COUNT(DISTINCT g.gameStateId) AS games, "
            + "COUNT(DISTINCT CASE WHEN g.result = 'CLEAR' THEN g.gameStateId END) AS clears "
            + "FROM GameEquipmentEntity e JOIN e.gameState g "
            + "WHERE g.result IN ('CLEAR', 'DEFEAT') AND g.updatedAt >= :since AND g.difficulty IN :difficulties "
            + "AND e.helmet IS NOT NULL GROUP BY e.helmet.helmetId")
    List<ItemPickRow> countHelmetPicks(@Param("since") LocalDateTime since, @Param("difficulties") Collection<Difficulty> difficulties);
}
