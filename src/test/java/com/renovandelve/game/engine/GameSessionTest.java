package com.renovandelve.game.engine;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 게임 세션의 단계 전환: 전환할 때 함께 비워야 하는 값이 남지 않는지 본다.
 */
class GameSessionTest {

    private GameSession session;

    @BeforeEach
    void setUp() {
        session = new GameSession();
        session.setTempAtkBonus(5);
        session.setTempDefBonus(3);
    }

    @Test
    @DisplayName("새 전투에 들어가면 지난 전투의 기록과 조우 선택지를 비운다")
    void enterBattleStartsClean() {
        session.setExtraActionUsed(true);
        session.setLastSkillId(3L);
        session.setBattleTurns(4);
        session.setChoices(new ArrayList<>(List.of(new EncounterChoice())));

        session.enterBattle("BOSS", "서사", List.of(new SessionMonster()), null, PathChoice.DANGER);

        assertThat(session.getPhase()).isEqualTo(GameSession.PHASE_BATTLE);
        assertThat(session.getPath()).isEqualTo("DANGER");
        assertThat(session.getPathNote()).isEqualTo(PathChoice.DANGER.battleNote());
        assertThat(session.isExtraActionUsed()).isFalse();
        assertThat(session.getLastSkillId()).isNull();
        assertThat(session.getBattleTurns()).isZero();
        assertThat(session.getChoices()).isEmpty();
        assertThat(session.getTempAtkBonus()).isEqualTo(5); // 탐험 중에 마신 물약은 다음 전투에 쓴다
    }

    @Test
    @DisplayName("상점을 열면 전리품 후보를 비우고 재입고 횟수를 처음으로 되돌린다")
    void openShopClosesReward() {
        session.setReward(new RewardOptions());
        session.setShopRerolls(2);

        session.openShop(List.of(new ShopStockItem()));

        assertThat(session.getPhase()).isEqualTo(GameSession.PHASE_SHOP);
        assertThat(session.getReward()).isNull();
        assertThat(session.getShop()).hasSize(1);
        assertThat(session.getShopRerolls()).isZero();
    }

    @Test
    @DisplayName("재입고하면 진열을 바꾸고 횟수를 센다")
    void restockCounts() {
        session.openShop(List.of(new ShopStockItem()));

        session.restockShop(List.of(new ShopStockItem(), new ShopStockItem()));

        assertThat(session.getShop()).hasSize(2);
        assertThat(session.getShopRerolls()).isEqualTo(1);
    }

    @Test
    @DisplayName("노드를 떠나면 적, 선택지, 진열품, 일시 강화가 남지 않는다")
    void leaveNodeClearsEverything() {
        session.enterBattle("BATTLE", "서사", List.of(new SessionMonster()), null, PathChoice.SAFE);
        session.openShop(List.of(new ShopStockItem()));

        session.leaveNode(GameSession.PHASE_REST);

        assertThat(session.getPhase()).isEqualTo(GameSession.PHASE_REST);
        assertThat(session.getMonsters()).isEmpty();
        assertThat(session.getChoices()).isEmpty();
        assertThat(session.getShop()).isEmpty();
        assertThat(session.getTempAtkBonus()).isZero();
        assertThat(session.getTempDefBonus()).isZero();
    }

    @Test
    @DisplayName("적의 HP를 올리면 지금 HP도 함께 차고, 공격력은 1 아래로 내려가지 않는다")
    void scaleMonster() {
        SessionMonster monster = new SessionMonster();
        monster.setMaxHp(100);
        monster.setCurrentHp(100);
        monster.setAtk(10);

        monster.scaleHp(1.2);
        monster.enrage(1.3);

        assertThat(monster.getMaxHp()).isEqualTo(120);
        assertThat(monster.getCurrentHp()).isEqualTo(120);
        assertThat(monster.getAtk()).isEqualTo(13);
        assertThat(monster.isEnraged()).isTrue();

        monster.scaleAttack(0.01);
        assertThat(monster.getAtk()).isEqualTo(1);
    }
}
