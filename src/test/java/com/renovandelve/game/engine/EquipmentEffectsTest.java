package com.renovandelve.game.engine;

import com.renovandelve.catalog.domain.EquipmentSet;
import com.renovandelve.catalog.domain.EquipmentTrait;
import com.renovandelve.catalog.domain.skillentity.SkillEntity;
import com.renovandelve.catalog.domain.armorentity.ArmorEntity;
import com.renovandelve.catalog.domain.helmetentity.HelmetEntity;
import com.renovandelve.catalog.domain.weaponentity.Type;
import com.renovandelve.catalog.domain.weaponentity.WeaponEntity;
import com.renovandelve.game.domain.GameEquipmentEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** 장비 종류의 특성과 영웅 장비의 고유 효과. 기대값은 {@link EquipmentTrait}의 수치에서 읽는다 */
class EquipmentEffectsTest {

    /** 비율 비교 허용 오차 */
    private static final double EPS = 1e-9;

    @Test
    @DisplayName("모든 무기 종류는 특성을 하나 갖는다")
    void everyWeaponTypeHasATrait() {
        for (Type type : Type.values()) {
            assertThat(WeaponEntity.builder().type(type).build().traits()).as(type.name())
                    .hasSize(1).noneMatch(EquipmentTrait::unique);
        }
    }

    @Test
    @DisplayName("모든 갑옷 종류는 특성을 하나 갖는다")
    void everyArmorTypeHasATrait() {
        for (com.renovandelve.catalog.domain.armorentity.Type type : com.renovandelve.catalog.domain.armorentity.Type.values()) {
            assertThat(ArmorEntity.builder().type(type).build().traits()).as(type.name())
                    .hasSize(1).noneMatch(EquipmentTrait::unique);
        }
    }

    @Test
    @DisplayName("모든 투구 종류는 특성을 하나 갖는다")
    void everyHelmetTypeHasATrait() {
        for (com.renovandelve.catalog.domain.helmetentity.Type type : com.renovandelve.catalog.domain.helmetentity.Type.values()) {
            assertThat(HelmetEntity.builder().type(type).build().traits()).as(type.name())
                    .hasSize(1).noneMatch(EquipmentTrait::unique);
        }
    }

    @Test
    @DisplayName("고유 효과 번호가 있으면 종류 특성 뒤에 고유 효과가 붙고, 모르는 번호는 무시한다")
    void uniqueFollowsTypeTrait() {
        assertThat(WeaponEntity.builder().type(Type.SWORD).specialEffect((short) 1).build().traits())
                .containsExactly(EquipmentTrait.FLOW, EquipmentTrait.PURGE);
        assertThat(WeaponEntity.builder().type(Type.SWORD).specialEffect((short) 999).build().traits())
                .containsExactly(EquipmentTrait.FLOW);
    }

    @Test
    @DisplayName("설명의 숫자는 실제 수치에서 만들어지고 자리표시자가 남지 않는다")
    void descriptionCarriesTheValue() {
        for (EquipmentTrait trait : EquipmentTrait.values()) {
            assertThat(trait.description()).as(trait.name()).doesNotContain("{", "}").isNotBlank();
            assertThat(trait.getTitle()).as(trait.name()).isNotBlank();
        }
    }

    @Test
    @DisplayName("장비가 없으면 아무 효과도 없다")
    void nothingWorn() {
        EquipmentEffects none = EquipmentEffects.of(null);

        assertThat(none.critBonus()).isZero();
        assertThat(none.attackMultiplier(1, 100, 0)).isEqualTo(1.0);
        assertThat(none.damageTakenMultiplier(3, 0, 1, 100)).isEqualTo(1.0);
        assertThat(none.healingMultiplier()).isEqualTo(1.0);
        assertThat(wear(null, null, null).goldMultiplier()).isEqualTo(1.0);
    }

    @Test
    @DisplayName("검: 직전과 다른 스킬일 때만 피해가 늘고, 첫 스킬에는 붙지 않는다")
    void swordFlow() {
        EquipmentEffects sword = weapon(Type.SWORD, 0);

        assertThat(sword.skillChangeMultiplier(null, 1L)).isEqualTo(1.0);
        assertThat(sword.skillChangeMultiplier(1L, 1L)).isEqualTo(1.0);
        assertThat(sword.skillChangeMultiplier(1L, 2L)).isEqualTo(1 + EquipmentTrait.FLOW.getValue(), within(EPS));
    }

    @Test
    @DisplayName("지팡이: 출혈·화상·독만 1스택 더 걸고 기절은 늘리지 않는다")
    void staffAmplifiesDots() {
        EquipmentEffects staff = weapon(Type.STAFF, 0);

        assertThat(staff.extraStacks(StatusEffect.BLEED)).isEqualTo(1);
        assertThat(staff.extraStacks(StatusEffect.BURN)).isEqualTo(1);
        assertThat(staff.extraStacks(StatusEffect.POISON)).isEqualTo(1);
        assertThat(staff.extraStacks(StatusEffect.STUN)).isZero();
        assertThat(staff.extraStacks(null)).isZero();
    }

    @Test
    @DisplayName("사슬: 살아 있는 적이 둘 이상일 때만 덜 맞는다")
    void chainAgainstGroups() {
        EquipmentEffects chain = armor(com.renovandelve.catalog.domain.armorentity.Type.CHAIN, 0);

        assertThat(chain.damageTakenMultiplier(1, 5, 100, 100)).isEqualTo(1.0);
        assertThat(chain.damageTakenMultiplier(2, 5, 100, 100)).isEqualTo(1 - EquipmentTrait.SPREAD.getValue(), within(EPS));
    }

    @Test
    @DisplayName("철모: 전투 첫 턴에만 덜 맞고, 광륜의 투구는 정해진 턴까지 이어진다")
    void ironHelmetFirstTurn() {
        EquipmentEffects iron = helmet(com.renovandelve.catalog.domain.helmetentity.Type.METAL, 0);
        assertThat(iron.damageTakenMultiplier(1, 0, 100, 100)).isEqualTo(1 - EquipmentTrait.BRACE.getValue(), within(EPS));
        assertThat(iron.damageTakenMultiplier(1, 1, 100, 100)).isEqualTo(1.0);

        EquipmentEffects halo = helmet(com.renovandelve.catalog.domain.helmetentity.Type.METAL, EquipmentTrait.HALO.getCode());
        int turns = (int) EquipmentTrait.HALO.getValue();
        assertThat(halo.damageTakenMultiplier(1, turns - 1, 100, 100)).isLessThan(1.0);
        assertThat(halo.damageTakenMultiplier(1, turns, 100, 100)).isEqualTo(1.0);
    }

    @Test
    @DisplayName("가면: HP가 정해진 비율 이하일 때만 공격력이 오른다")
    void maskFrenzy() {
        EquipmentEffects mask = helmet(com.renovandelve.catalog.domain.helmetentity.Type.MASK, 0);

        int threshold = (int) Math.round(100 * EquipmentTrait.FRENZY_HP_RATIO);
        assertThat(mask.attackMultiplier(threshold + 1, 100, 0)).isEqualTo(1.0);
        assertThat(mask.attackMultiplier(threshold, 100, 0)).isEqualTo(1 + EquipmentTrait.FRENZY.getValue(), within(EPS));
    }

    @Test
    @DisplayName("악마의 가면: 늘 공격력이 오르는 대신 회복이 준다")
    void demonMaskCurse() {
        EquipmentEffects cursed = helmet(com.renovandelve.catalog.domain.helmetentity.Type.MASK, EquipmentTrait.CURSE.getCode());

        assertThat(cursed.attackMultiplier(100, 100, 0)).isGreaterThan(1.0);
        assertThat(cursed.healingMultiplier()).isLessThan(1.0);
    }

    @Test
    @DisplayName("기사단 판금 갑옷: HP가 절반 이하일 때만 덜 맞는다")
    void knightOath() {
        EquipmentEffects oath = armor(com.renovandelve.catalog.domain.armorentity.Type.METAL, EquipmentTrait.OATH.getCode());

        assertThat(oath.damageTakenMultiplier(1, 5, 51, 100)).isEqualTo(1.0);
        assertThat(oath.damageTakenMultiplier(1, 5, 50, 100)).isEqualTo(1 - EquipmentTrait.OATH.getValue(), within(EPS));
    }

    @Test
    @DisplayName("새 영웅 장비: 성좌, 그림자 걸음, 용비늘, 예지, 황금 손, 월식이 정해진 조건에서만 켜진다")
    void newUniqueEffects() {
        EquipmentEffects robe = armor(com.renovandelve.catalog.domain.armorentity.Type.CLOTH, EquipmentTrait.CONSTELLATION.getCode());
        assertThat(robe.skillMultiplier(SkillEntity.builder().cooldown((short) 3).build())).isEqualTo(1.2, within(EPS));
        assertThat(robe.skillMultiplier(SkillEntity.builder().cooldown((short) 2).build())).isEqualTo(1.0);

        EquipmentEffects leather = armor(com.renovandelve.catalog.domain.armorentity.Type.LEATHER, EquipmentTrait.SHADOW_STEP.getCode());
        assertThat(leather.evadeChance()).isEqualTo(0.25, within(EPS));

        EquipmentEffects chain = armor(com.renovandelve.catalog.domain.armorentity.Type.CHAIN, EquipmentTrait.DRAGON_SCALE.getCode());
        assertThat(chain.damageTakenMultiplier(1, 5, 100, 100)).isEqualTo(1 - EquipmentTrait.SPREAD.getValue(), within(EPS));

        EquipmentEffects hood = helmet(com.renovandelve.catalog.domain.helmetentity.Type.CLOTH, EquipmentTrait.FORESIGHT.getCode());
        assertThat(hood.intentMultiplier(MonsterIntent.HEAVY)).isEqualTo(1.2, within(EPS));
        assertThat(hood.intentMultiplier(MonsterIntent.ATTACK)).isEqualTo(1.0);

        EquipmentEffects hat = helmet(com.renovandelve.catalog.domain.helmetentity.Type.LEATHER, EquipmentTrait.GOLDEN_HAND.getCode());
        assertThat(hat.attackMultiplier(100, 100, 599)).isEqualTo(1.05, within(EPS));
        assertThat(hat.attackMultiplier(100, 100, 9000)).isEqualTo(1.15, within(EPS));

        assertThat(weapon(Type.DAGGER, EquipmentTrait.ECLIPSE.getCode()).critDamageBonus()).isEqualTo(0.4, within(EPS));
    }

    @Test
    @DisplayName("세트: 2개면 첫 효과, 3개면 둘째 효과까지 켜지고 1개로는 켜지지 않는다")
    void setBonuses() {
        EquipmentEffects one = set(EquipmentSet.RAMPART, null, null);
        EquipmentEffects two = set(EquipmentSet.RAMPART, EquipmentSet.RAMPART, EquipmentSet.PILGRIM);
        EquipmentEffects three = set(EquipmentSet.RAMPART, EquipmentSet.RAMPART, EquipmentSet.RAMPART);

        assertThat(one.defenseBonus()).isZero();
        assertThat(two.defenseBonus()).isEqualTo(3);
        assertThat(two.guardDamageMultiplier()).isEqualTo(1.0);
        assertThat(three.guardDamageMultiplier()).isEqualTo(0.75, within(EPS));
    }

    @Test
    @DisplayName("세트마다 효과가 실제 수치에 들어간다")
    void everySetWorks() {
        SkillEntity skill = SkillEntity.builder().cooldown((short) 1).build();
        assertThat(full(EquipmentSet.HEAVENLY).damageTakenMultiplier(1, 5, 100, 100)).isEqualTo(0.92, within(EPS));
        assertThat(full(EquipmentSet.HEAVENLY).setVictoryHealRatio()).isEqualTo(0.06, within(EPS));
        assertThat(full(EquipmentSet.ABYSSAL).attackMultiplier(100, 100, 0)).isEqualTo(1.08, within(EPS));
        assertThat(full(EquipmentSet.ABYSSAL).critBonus()).isEqualTo(0.10, within(EPS));
        assertThat(full(EquipmentSet.PILGRIM).setVictoryHealRatio()).isEqualTo(0.05, within(EPS));
        assertThat(full(EquipmentSet.PILGRIM).goldMultiplier()).isEqualTo(1.2, within(EPS));
        assertThat(full(EquipmentSet.PILGRIM).expMultiplier()).isEqualTo(1.2, within(EPS));
        assertThat(full(EquipmentSet.ARCANE).skillMultiplier(skill)).isEqualTo(1.08, within(EPS));
        assertThat(full(EquipmentSet.ARCANE).extraStacks(StatusEffect.POISON)).isEqualTo(1);
        assertThat(full(EquipmentSet.ARCANE).extraStacks(StatusEffect.STUN)).isZero();
        assertThat(full(EquipmentSet.SHADOW).critBonus()).isEqualTo(0.08, within(EPS));
        assertThat(full(EquipmentSet.SHADOW).evadeChance()).isEqualTo(0.10, within(EPS));
    }

    @Test
    @DisplayName("켜진 세트 효과를 효과마다 한 줄로 알린다")
    void activeSetLines() {
        assertThat(EquipmentSet.activeOf(Arrays.asList(EquipmentSet.ABYSSAL, null, EquipmentSet.ABYSSAL)))
                .containsExactly("마계 군주 2세트 — 공격력 +8%");
        assertThat(EquipmentSet.activeOf(List.of(EquipmentSet.ABYSSAL, EquipmentSet.ABYSSAL, EquipmentSet.ABYSSAL))).hasSize(2);
        assertThat(EquipmentSet.ABYSSAL.note()).isEqualTo("마계 군주 세트 — 2개 공격력 +8%, 3개 치명타 확률 +10%");
    }

    // 헬퍼 메서드

    private static EquipmentEffects set(EquipmentSet weapon, EquipmentSet armor, EquipmentSet helmet) {
        return wear(WeaponEntity.builder().equipmentSet(weapon).build(), ArmorEntity.builder().equipmentSet(armor).build(),
                HelmetEntity.builder().equipmentSet(helmet).build());
    }

    private static EquipmentEffects full(EquipmentSet set) {
        return set(set, set, set);
    }

    private static EquipmentEffects wear(WeaponEntity weapon, ArmorEntity armor, HelmetEntity helmet) {
        return EquipmentEffects.of(GameEquipmentEntity.builder().weapon(weapon).armor(armor).helmet(helmet).build());
    }

    private static EquipmentEffects weapon(Type type, int unique) {
        return wear(WeaponEntity.builder().type(type).specialEffect((short) unique).build(), null, null);
    }

    private static EquipmentEffects armor(com.renovandelve.catalog.domain.armorentity.Type type, int unique) {
        return wear(null, ArmorEntity.builder().type(type).specialEffect((short) unique).build(), null);
    }

    private static EquipmentEffects helmet(com.renovandelve.catalog.domain.helmetentity.Type type, int unique) {
        return wear(null, null, HelmetEntity.builder().type(type).specialEffect((short) unique).build());
    }
}
