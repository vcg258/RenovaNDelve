package com.renovandelve.game.engine;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class AlignmentTest {

    @Test
    @DisplayName("임계치(3) 미만이면 어느 세력의 가호도 없다")
    void noBlessingBelowThreshold() {
        Alignment alignment = new Alignment(2, 1, 0);

        assertThat(alignment.dominant()).isNull();
        assertThat(alignment.blessing()).isNull();
        assertThat(alignment.attackMultiplier()).isEqualTo(1.0);
        assertThat(alignment.goldMultiplier()).isEqualTo(1.0);
        assertThat(alignment.victoryHealRatio()).isZero();
    }

    @Test
    @DisplayName("동률이면 가호가 없다 - 골고루 고르는 플레이는 보상받지 못한다")
    void tieGivesNoBlessing() {
        assertThat(new Alignment(3, 3, 0).dominant()).isNull();
        assertThat(new Alignment(4, 4, 4).dominant()).isNull();
    }

    @Test
    @DisplayName("천상: 승리 시 회복만 있고 다른 배율은 그대로")
    void heavenBlessing() {
        Alignment alignment = new Alignment(4, 1, 2);

        assertThat(alignment.dominant()).isEqualTo(Faction.HEAVEN);
        assertThat(alignment.victoryHealRatio()).isGreaterThan(0);
        assertThat(alignment.attackMultiplier()).isEqualTo(1.0);
        assertThat(alignment.damageTakenMultiplier()).isEqualTo(1.0);
    }

    @Test
    @DisplayName("마계: 공격력이 오르는 대신 받는 피해도 오른다")
    void abyssBlessingHasPrice() {
        Alignment alignment = new Alignment(0, 5, 2);

        assertThat(alignment.dominant()).isEqualTo(Faction.ABYSS);
        assertThat(alignment.attackMultiplier()).isGreaterThan(1.0);
        assertThat(alignment.damageTakenMultiplier()).isGreaterThan(1.0);
        assertThat(alignment.goldMultiplier()).isEqualTo(1.0);
    }

    @Test
    @DisplayName("인간: 골드 획득만 오른다")
    void humanBlessing() {
        Alignment alignment = new Alignment(1, 0, 4);

        assertThat(alignment.dominant()).isEqualTo(Faction.HUMAN);
        assertThat(alignment.goldMultiplier()).isGreaterThan(1.0);
        assertThat(alignment.damageTakenMultiplier()).isEqualTo(1.0);
    }

    /* ==================== 단계별 가호 ==================== */

    @Test
    @DisplayName("가호 단계는 단독 1위 세력의 점수가 4 / 9 / 16에 닿을 때마다 오른다 (2026-12-19: 3 / 7 / 12에서는 스테이지 3이면 3단계였다)")
    void tierRisesWithScore() {
        assertThat(new Alignment(3, 0, 0).tier()).isZero();
        assertThat(new Alignment(4, 0, 0).tier()).isEqualTo(1);
        assertThat(new Alignment(8, 0, 0).tier()).isEqualTo(1);
        assertThat(new Alignment(9, 0, 0).tier()).isEqualTo(2);
        assertThat(new Alignment(15, 0, 0).tier()).isEqualTo(2);
        assertThat(new Alignment(16, 0, 0).tier()).isEqualTo(3);
        assertThat(new Alignment(20, 0, 0).tier()).isEqualTo(3); // 3단계가 끝
    }

    @Test
    @DisplayName("점수가 높아도 동률이면 단계가 없다")
    void tieHasNoTierEvenWithHighScore() {
        Alignment alignment = new Alignment(16, 16, 0);

        assertThat(alignment.tier()).isZero();
        assertThat(alignment.nextTierAt()).isNull();
        assertThat(alignment.bonusRelicOptions()).isZero();
    }

    @Test
    @DisplayName("1단계 수치 (2026-11-29: 마계만 고르는 것이 최선이 되어 공격 +10%, 받는 피해 +8%로 바꿨다)")
    void firstTierNumbers() {
        assertThat(new Alignment(4, 0, 0).victoryHealRatio()).isCloseTo(0.06, within(1e-9));
        assertThat(new Alignment(0, 4, 0).attackMultiplier()).isCloseTo(1.10, within(1e-9));
        assertThat(new Alignment(0, 4, 0).damageTakenMultiplier()).isCloseTo(1.08, within(1e-9));
        assertThat(new Alignment(0, 4, 0).lifestealRatio()).isCloseTo(0.02, within(1e-9));
        assertThat(new Alignment(4, 0, 0).lifestealRatio()).isZero();
        assertThat(new Alignment(0, 0, 4).goldMultiplier()).isCloseTo(1.20, within(1e-9));
    }

    @Test
    @DisplayName("단계가 오를수록 가호가 강해진다")
    void higherTierIsStronger() {
        assertThat(new Alignment(9, 0, 0).victoryHealRatio()).isGreaterThan(new Alignment(4, 0, 0).victoryHealRatio());
        assertThat(new Alignment(16, 0, 0).victoryHealRatio()).isGreaterThan(new Alignment(9, 0, 0).victoryHealRatio());
        assertThat(new Alignment(0, 16, 1).attackMultiplier()).isGreaterThan(new Alignment(0, 9, 1).attackMultiplier());
        assertThat(new Alignment(1, 0, 16).goldMultiplier()).isGreaterThan(new Alignment(1, 0, 9).goldMultiplier());
    }

    @Test
    @DisplayName("3단계에서만 보상 후보가 늘고, 세력마다 늘어나는 종류가 다르다")
    void thirdTierAddsRewardOption() {
        Alignment heaven = new Alignment(16, 0, 0);
        Alignment abyss = new Alignment(0, 16, 0);
        Alignment human = new Alignment(0, 0, 16);

        assertThat(heaven.bonusConsumableOptions()).isEqualTo(1);
        assertThat(heaven.bonusRelicOptions()).isZero();
        assertThat(abyss.bonusRelicOptions()).isEqualTo(1);
        assertThat(abyss.bonusSkillOptions()).isZero();
        assertThat(human.bonusSkillOptions()).isEqualTo(1);
        assertThat(human.bonusConsumableOptions()).isZero();

        assertThat(new Alignment(15, 0, 0).bonusConsumableOptions()).isZero(); // 2단계까지는 없다
    }

    @Test
    @DisplayName("다음 단계에 필요한 점수와 가호 설명에 단계가 드러난다")
    void nextTierAndDescription() {
        assertThat(new Alignment(1, 0, 0).nextTierAt()).isNull();
        assertThat(new Alignment(4, 0, 0).nextTierAt()).isEqualTo(9);
        assertThat(new Alignment(10, 0, 0).nextTierAt()).isEqualTo(16);
        assertThat(new Alignment(16, 0, 0).nextTierAt()).isNull();

        assertThat(new Alignment(0, 9, 0).blessing()).contains("2단계").contains("+15%");
        assertThat(new Alignment(0, 0, 16).blessing()).contains("3단계").contains("스킬 후보 +1");
    }

    /* ==================== 헌신 보상 ==================== */

    @Test
    @DisplayName("헌신 보상은 3단계 기준을 넘긴 단독 1위 세력을 고를 때만 붙는다")
    void devotionOnlyBeyondThirdTier() {
        assertThat(new Alignment(16, 0, 0).isDevotion(Faction.HEAVEN)).isFalse(); // 막 3단계에 닿은 선택
        assertThat(new Alignment(17, 0, 0).isDevotion(Faction.HEAVEN)).isTrue();
        assertThat(new Alignment(17, 0, 0).isDevotion(Faction.ABYSS)).isFalse();  // 고른 세력이 1위가 아니다
        assertThat(new Alignment(17, 17, 0).isDevotion(Faction.HEAVEN)).isFalse(); // 동률이면 가호도 헌신도 없다
        assertThat(new Alignment(0, 0, 18).isDevotion(Faction.HUMAN)).isTrue();
        assertThat(new Alignment(17, 0, 0).isDevotion(null)).isFalse();
    }

    @Test
    @DisplayName("헌신 보상 문구는 세력마다 다르다")
    void devotionText() {
        assertThat(Alignment.devotionText(Faction.HEAVEN)).contains("최대 HP");
        assertThat(Alignment.devotionText(Faction.ABYSS)).contains("공격력");
        assertThat(Alignment.devotionText(Faction.HUMAN)).contains("골드");
    }

    @Test
    @DisplayName("변신: 단독 1위 세력의 가호가 2단계(성향 9)에 닿으면 그 세력의 모습이 된다")
    void formAtSecondTier() {
        assertThat(new Alignment(8, 0, 0).form()).isNull();
        assertThat(new Alignment(9, 0, 0).form()).isEqualTo(FactionForm.SERAPH);
        assertThat(new Alignment(0, 9, 4).form()).isEqualTo(FactionForm.FIEND);
        assertThat(new Alignment(1, 3, 16).form()).isEqualTo(FactionForm.AWAKENED);
    }

    @Test
    @DisplayName("변신: 동률이 되면 풀린다 (저장하지 않고 성향에서 계산한다)")
    void formFollowsDominant() {
        assertThat(new Alignment(9, 9, 0).form()).isNull();
        assertThat(new Alignment(10, 9, 0).form()).isEqualTo(FactionForm.SERAPH);
    }

    @Test
    @DisplayName("마계화의 피의 대가는 최대 HP의 6%를 올림한 값이다 (2026-12-18: 10%에서는 마계화가 클리어율을 낮췄다)")
    void bloodPriceRoundsUp() {
        assertThat(FactionForm.bloodPrice(125)).isEqualTo(8);
        assertThat(FactionForm.bloodPrice(50)).isEqualTo(3);
        assertThat(FactionForm.bloodPrice(1)).isEqualTo(1);
    }

    @Test
    @DisplayName("변신 규칙 설명은 상수에서 만든다 (수치를 바꾸면 문구도 따라간다)")
    void formRuleTextUsesConstants() {
        assertThat(FactionForm.SERAPH.rule()).contains("40%");
        assertThat(FactionForm.FIEND.rule()).contains("6%");
        assertThat(FactionForm.AWAKENED.faction()).isEqualTo(Faction.HUMAN);
        assertThat(FactionForm.AWAKENED.rule()).contains("전투마다 한 번");
        assertThat(FactionForm.AWAKENED.rule()).contains("HP가 절반 이하");
    }
}
