package com.renovandelve.game.repository;

import com.renovandelve.game.domain.GameSkillSlotEntity;
import com.renovandelve.game.domain.gamestateentity.Difficulty;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;


public interface GameSkillSlotRepository extends JpaRepository<GameSkillSlotEntity, Long> {
    // 현재 장착 중인 스킬 조회

    // 스킬 하나 조회

    /** 운영 통계: 끝난 원정의 최종 스킬별 원정 수와 클리어 수 (기본 공격 제외) */
    @Query("SELECT s.skill.skillId AS itemId, COUNT(DISTINCT g.gameStateId) AS games, "
            + "COUNT(DISTINCT CASE WHEN g.result = 'CLEAR' THEN g.gameStateId END) AS clears "
            + "FROM GameSkillSlotEntity s JOIN s.gameState g "
            + "WHERE g.result IN ('CLEAR', 'DEFEAT') AND g.updatedAt >= :since AND g.difficulty IN :difficulties "
            + "AND s.skill.basic = false GROUP BY s.skill.skillId")
    List<ItemPickRow> countSkillPicks(@Param("since") LocalDateTime since, @Param("difficulties") Collection<Difficulty> difficulties);
}
