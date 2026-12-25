package com.renovandelve.game.engine;

import com.renovandelve.catalog.domain.EquipmentTrait;
import com.renovandelve.catalog.domain.armorentity.ArmorEntity;
import com.renovandelve.catalog.domain.helmetentity.HelmetEntity;
import com.renovandelve.catalog.domain.weaponentity.Type;
import com.renovandelve.catalog.domain.weaponentity.WeaponEntity;
import com.renovandelve.game.domain.GameEquipmentEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** 장비 종류의 특성과 영웅 장비의 고유 효과. 기대값은 {@link EquipmentTrait}의 수치에서 읽는다 */
class EquipmentEffectsTest {

    /** 비율 비교 허용 오차 */
    private static final double EPS = 1e-9;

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

    @ParameterizedTest
    @EnumSource(Type.class)
    @DisplayName("모든 무기 종류는 특성을 하나 갖는다")
    void everyWeaponTypeHasATrait(Type type) {
        assertThat(WeaponEntity.builder().type(type).build().traits()).hasSize(1).noneMatch(EquipmentTrait::unique);
    }

    @ParameterizedTest
    @EnumSource(com.renovandelve.catalog.domain.armorentity.Type.class)
    @DisplayName("모든 갑옷 종류는 특성을 하나 갖는다")
    void everyArmorTypeHasATrait(com.renovandelve.catalog.domain.armorentity.Type type) {
        assertThat(ArmorEntity.builder().type(type).build().traits()).hasSize(1).noneMatch(EquipmentTrait::unique);
    }

    @ParameterizedTest
    @EnumSource(com.renovandelve.catalog.domain.helmetentity.Type.class)
    @DisplayName("모든 투구 종류는 특성을 하나 갖는다")
    void everyHelmetTypeHasATrait(com.renovandelve.catalog.domain.helmetentity.Type type) {
        assertThat(HelmetEntity.builder().type(type).build().traits()).hasSize(1).noneMatch(EquipmentTrait::unique);
    }

    @Test
    @DisplayName("고유 효과 번호가 있으면 종류 특성 뒤에 고유 효과가 붙고, 모르는 번호는 무시한다")
    void uniqueFollowsTypeTrait() {
        assertThat(WeaponEntity.builder().type(Type.SWORD).specialEffect((short) 1).build().traits())
                .containsExactly(EquipmentTrait.FLOW, EquipmentTrait.PURGE);
        assertThat(WeaponEntity.builder().type(Type.SWORD).specialEffect((short) 999).build().traits())
                .containsExactly(EquipmentTrait.FLOW);
    }

    @ParameterizedTest
    @EnumSource(EquipmentTrait.class)
    @DisplayName("설명의 숫자는 실제 수치에서 만들어지고 자리표시자가 남지 않는다")
    void descriptionCarriesTheValue(EquipmentTrait trait) {
        assertThat(trait.description()).doesNotContain("{", "}").isNotBlank();
        assertThat(trait.title()).isNotBlank();
    }

    @Test
    @DisplayName("장비가 없으면 아무 효과도 없다")
    void nothingWorn() {
        EquipmentEffects none = EquipmentEffects.of(null);

        assertThat(none.critBonus()).isZero();
        assertThat(none.attackMultiplier(1, 100)).isEqualTo(1.0);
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
        assertThat(sword.skillChangeMultiplier(1L, 2L)).isEqualTo(1 + EquipmentTrait.FLOW.value(), within(EPS));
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
        assertThat(chain.damageTakenMultiplier(2, 5, 100, 100)).isEqualTo(1 - EquipmentTrait.SPREAD.value(), within(EPS));
    }

    @Test
    @DisplayName("철모: 전투 첫 턴에만 덜 맞고, 광륜의 투구는 정해진 턴까지 이어진다")
    void ironHelmetFirstTurn() {
        EquipmentEffects iron = helmet(com.renovandelve.catalog.domain.helmetentity.Type.METAL, 0);
        assertThat(iron.damageTakenMultiplier(1, 0, 100, 100)).isEqualTo(1 - EquipmentTrait.BRACE.value(), within(EPS));
        assertThat(iron.damageTakenMultiplier(1, 1, 100, 100)).isEqualTo(1.0);

        EquipmentEffects halo = helmet(com.renovandelve.catalog.domain.helmetentity.Type.METAL, EquipmentTrait.HALO.code());
        int turns = (int) EquipmentTrait.HALO.value();
        assertThat(halo.damageTakenMultiplier(1, turns - 1, 100, 100)).isLessThan(1.0);
        assertThat(halo.damageTakenMultiplier(1, turns, 100, 100)).isEqualTo(1.0);
    }

    @Test
    @DisplayName("가면: HP가 정해진 비율 이하일 때만 공격력이 오른다")
    void maskFrenzy() {
        EquipmentEffects mask = helmet(com.renovandelve.catalog.domain.helmetentity.Type.MASK, 0);

        int threshold = (int) Math.round(100 * EquipmentTrait.FRENZY_HP_RATIO);
        assertThat(mask.attackMultiplier(threshold + 1, 100)).isEqualTo(1.0);
        assertThat(mask.attackMultiplier(threshold, 100)).isEqualTo(1 + EquipmentTrait.FRENZY.value(), within(EPS));
    }

    @Test
    @DisplayName("악마의 가면: 늘 공격력이 오르는 대신 회복이 준다")
    void demonMaskCurse() {
        EquipmentEffects cursed = helmet(com.renovandelve.catalog.domain.helmetentity.Type.MASK, EquipmentTrait.CURSE.code());

        assertThat(cursed.attackMultiplier(100, 100)).isGreaterThan(1.0);
        assertThat(cursed.healingMultiplier()).isLessThan(1.0);
    }

    @Test
    @DisplayName("기사단 판금 갑옷: HP가 절반 이하일 때만 덜 맞는다")
    void knightOath() {
        EquipmentEffects oath = armor(com.renovandelve.catalog.domain.armorentity.Type.METAL, EquipmentTrait.OATH.code());

        assertThat(oath.damageTakenMultiplier(1, 5, 51, 100)).isEqualTo(1.0);
        assertThat(oath.damageTakenMultiplier(1, 5, 50, 100)).isEqualTo(1 - EquipmentTrait.OATH.value(), within(EPS));
    }
}
