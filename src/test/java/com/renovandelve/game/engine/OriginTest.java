package com.renovandelve.game.engine;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 출신: 결말을 보면 열리고, 시작 능력치·성향·골드·예산을 바꾼다.
 */
class OriginTest {

    @Test
    @DisplayName("방랑자는 처음부터 열려 있고 아무것도 바꾸지 않는다")
    void wandererIsFree() {
        assertThat(Origin.WANDERER.unlocked(Set.of(), false)).isTrue();
        assertThat(Origin.WANDERER.maxHpDelta()).isZero();
        assertThat(Origin.WANDERER.attackDelta()).isZero();
        assertThat(Origin.WANDERER.goldBonus()).isZero();
        assertThat(Origin.WANDERER.budgetBonus()).isZero();
        assertThat(Origin.WANDERER.affinityFaction()).isNull();
    }

    @Test
    @DisplayName("세력 출신은 그 세력의 결말을 본 뒤에 열린다")
    void factionOriginNeedsItsEnding() {
        assertThat(Origin.PALADIN.unlocked(Set.of(), false)).isFalse();
        assertThat(Origin.PALADIN.unlocked(Set.of(Faction.ABYSS), true)).isFalse();
        assertThat(Origin.PALADIN.unlocked(Set.of(Faction.HEAVEN), false)).isTrue();
        assertThat(Origin.WARLOCK.unlocked(Set.of(Faction.ABYSS), false)).isTrue();
        assertThat(Origin.MERCENARY.unlocked(Set.of(Faction.HUMAN), false)).isTrue();
    }

    @Test
    @DisplayName("새벽의 순례자는 어느 쪽에도 기울지 않은 결말로 열린다")
    void pilgrimNeedsNeutralEnding() {
        assertThat(Origin.PILGRIM.unlocked(Set.of(Faction.HEAVEN, Faction.ABYSS, Faction.HUMAN), false)).isFalse();
        assertThat(Origin.PILGRIM.unlocked(Set.of(), true)).isTrue();
    }

    @Test
    @DisplayName("세력 출신은 그 세력 성향을 안고 시작한다")
    void factionOriginsStartWithAffinity() {
        assertThat(Origin.PALADIN.affinityFaction()).isEqualTo(Faction.HEAVEN);
        assertThat(Origin.WARLOCK.affinityFaction()).isEqualTo(Faction.ABYSS);
        assertThat(Origin.MERCENARY.affinityFaction()).isEqualTo(Faction.HUMAN);
        assertThat(Origin.PILGRIM.affinityFaction()).isNull();
        assertThat(Origin.STARTING_AFFINITY).isEqualTo(2);
    }

    @Test
    @DisplayName("코드로 찾고, 없거나 비면 방랑자")
    void parse() {
        assertThat(Origin.from("PALADIN")).isEqualTo(Origin.PALADIN);
        assertThat(Origin.from(null)).isEqualTo(Origin.WANDERER);
        assertThat(Origin.from("")).isEqualTo(Origin.WANDERER);
    }

    @Test
    @DisplayName("시작 효과 문구는 상수에서 만든다")
    void effectText() {
        assertThat(Origin.PALADIN.effect()).contains("천상 성향 2").contains("최대 HP +15").contains("공격 -2");
        assertThat(Origin.MERCENARY.effect()).contains("골드 +120");
        assertThat(Origin.PILGRIM.effect()).contains("포인트 +150");
        assertThat(Origin.WANDERER.effect()).isEqualTo("시작할 때 바뀌는 것이 없다");
    }
}
