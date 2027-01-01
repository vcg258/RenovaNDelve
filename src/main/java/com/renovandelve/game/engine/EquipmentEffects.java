package com.renovandelve.game.engine;

import com.renovandelve.catalog.domain.EquipmentSet;
import com.renovandelve.catalog.domain.EquipmentTrait;
import com.renovandelve.catalog.domain.skillentity.SkillEntity;
import com.renovandelve.game.domain.GameEquipmentEntity;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 착용 장비 -> 전투 패시브 효과 해석기. ({@link RelicEffects}, {@link SkillSynergies}와 짝을 이룬다)
 *
 * 어떤 장비가 어떤 특색을 갖는지는 장비 엔티티가, 수치는 {@link EquipmentTrait}이 갖는다.
 * 여기서는 언제 켜지는지(상대 수, 턴, HP)만 판정한다.
 */
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public class EquipmentEffects {

    /** 장비가 없는 상태 */
    public static final EquipmentEffects NONE = new EquipmentEffects(EnumSet.noneOf(EquipmentTrait.class), List.of());

    private final Set<EquipmentTrait> traits;
    /** 착용한 장비들의 세트 (세트가 없는 장비는 null) */
    private final List<EquipmentSet> sets;

    /**
     * 착용 중인 장비의 특색을 모은다.
     *
     * @param equipment 장비 슬롯 (없으면 null)
     * @return 장비 효과
     */
    public static EquipmentEffects of(GameEquipmentEntity equipment) {
        if (equipment == null) return NONE;
        Set<EquipmentTrait> traits = EnumSet.noneOf(EquipmentTrait.class);
        if (equipment.getWeapon() != null) traits.addAll(equipment.getWeapon().traits());
        if (equipment.getArmor() != null) traits.addAll(equipment.getArmor().traits());
        if (equipment.getHelmet() != null) traits.addAll(equipment.getHelmet().traits());
        return new EquipmentEffects(traits, setsOf(equipment));
    }

    /**
     * 착용한 장비들의 세트. 상점은 이 목록에서 한 부위만 바꿔 세트 효과가 어떻게 달라지는지 셈한다.
     *
     * @param equipment 장비 슬롯 (없으면 null)
     * @return 무기, 갑옷, 투구 순. 비었거나 세트가 없는 부위는 null
     */
    public static List<EquipmentSet> setsOf(GameEquipmentEntity equipment) {
        if (equipment == null) return Arrays.asList(null, null, null);
        return Arrays.asList(
                equipment.getWeapon() == null ? null : equipment.getWeapon().getEquipmentSet(),
                equipment.getArmor() == null ? null : equipment.getArmor().getEquipmentSet(),
                equipment.getHelmet() == null ? null : equipment.getHelmet().getEquipmentSet());
    }

    /** @return 세트를 2개 이상 갖췄으면 첫 효과의 수치, 아니면 0 */
    private double firstOf(EquipmentSet set) {
        return Collections.frequency(sets, set) >= EquipmentSet.FIRST_PIECES ? set.getFirstValue() : 0.0;
    }

    /** @return 세트를 모두 갖췄으면 둘째 효과의 수치, 아니면 0 */
    private double fullOf(EquipmentSet set) {
        return Collections.frequency(sets, set) >= EquipmentSet.FULL_PIECES ? set.getFullValue() : 0.0;
    }

    /** @return 이 특색을 가졌으면 그 수치, 아니면 0 */
    private double valueOf(EquipmentTrait trait) {
        return traits.contains(trait) ? trait.getValue() : 0.0;
    }

    // 공격

    /** @return 더해지는 치명타 확률 (단검, 그림자 도적단, 마계 군주) */
    public double critBonus() {
        return valueOf(EquipmentTrait.VITAL) + firstOf(EquipmentSet.SHADOW) + fullOf(EquipmentSet.ABYSSAL);
    }

    /** @return 월식의 단검: 치명타 피해에 더해지는 배율 */
    public double critDamageBonus() {
        return valueOf(EquipmentTrait.ECLIPSE);
    }

    /**
     * 쓰는 스킬에 따라 정해지는 피해 배율 (성좌의 로브, 궁정 마법사).
     *
     * @param skill 쓰는 스킬
     * @return 피해 배율
     */
    public double skillMultiplier(SkillEntity skill) {
        double constellation = skill.getCooldown() >= EquipmentTrait.CONSTELLATION_COOLDOWN
                ? valueOf(EquipmentTrait.CONSTELLATION) : 0.0;
        return 1.0 + constellation + firstOf(EquipmentSet.ARCANE);
    }

    /**
     * 예언자의 두건: 강공을 준비하는 적에게 주는 피해 배율.
     *
     * @param intent 적이 예고한 행동
     * @return 피해 배율
     */
    public double intentMultiplier(String intent) {
        return MonsterIntent.HEAVY.equals(intent) ? 1.0 + valueOf(EquipmentTrait.FORESIGHT) : 1.0;
    }

    /** @return 둔기: 무시하는 적 방어력 비율 */
    public double defenseIgnore() {
        return valueOf(EquipmentTrait.CRUSH);
    }

    /**
     * 검: 직전에 쓴 스킬과 다른 스킬이면 피해가 오른다.
     *
     * @param lastSkillId 이번 전투에서 직전에 쓴 스킬 (첫 스킬이면 null)
     * @param skillId     지금 쓰는 스킬
     * @return 피해 배율
     */
    public double skillChangeMultiplier(Long lastSkillId, Long skillId) {
        return lastSkillId == null || Objects.equals(lastSkillId, skillId) ? 1.0 : 1.0 + valueOf(EquipmentTrait.FLOW);
    }

    /**
     * 지팡이, 궁정 마법사: 지속 피해 상태이상을 걸 때 얹는 스택. 기절은 늘리지 않는다 (적이 계속 움직이지 못하게 된다).
     *
     * @param effect 상태이상 (null이면 상태이상 없는 스킬)
     * @return 추가 스택
     */
    public int extraStacks(StatusEffect effect) {
        return effect == null || effect == StatusEffect.STUN ? 0
                : (int) (valueOf(EquipmentTrait.AMPLIFY) + fullOf(EquipmentSet.ARCANE));
    }

    /**
     * 공격력 배율. 가면의 광기는 HP가 낮을 때만, 악마의 가면의 저주와 마계 군주 세트는 늘 켜져 있다.
     * 도적왕의 모자는 가진 골드만큼 오른다.
     *
     * @param currentHp 현재 HP
     * @param maxHp     최대 HP
     * @param gold      가진 골드
     * @return 공격력 배율
     */
    public double attackMultiplier(int currentHp, int maxHp, int gold) {
        double frenzy = currentHp <= maxHp * EquipmentTrait.FRENZY_HP_RATIO ? valueOf(EquipmentTrait.FRENZY) : 0.0;
        double goldenHand = Math.min(EquipmentTrait.GOLDEN_HAND_MAX, gold / EquipmentTrait.GOLDEN_HAND_UNIT * valueOf(EquipmentTrait.GOLDEN_HAND));
        return 1.0 + frenzy + goldenHand + valueOf(EquipmentTrait.CURSE) + firstOf(EquipmentSet.ABYSSAL);
    }

    /**
     * 멸망의 지팡이: 상태이상이 걸린 적에게 주는 피해 배율.
     *
     * @param buffs 적의 상태이상 스택
     * @return 피해 배율
     */
    public double afflictedMultiplier(Map<String, Integer> buffs) {
        boolean afflicted = buffs != null && buffs.values().stream().anyMatch(stack -> stack != null && stack > 0);
        return afflicted ? 1.0 + valueOf(EquipmentTrait.RUIN) : 1.0;
    }

    /** @return 심연의 철퇴: 단일 공격 피해가 다른 적에게 번지는 비율 */
    public double aftershockRatio() {
        return valueOf(EquipmentTrait.AFTERSHOCK);
    }

    /** @return 정화의 대검: 적을 쓰러뜨릴 때 회복하는 최대 HP 비율 */
    public double killHealRatio() {
        return valueOf(EquipmentTrait.PURGE);
    }

    // 방어

    /** @return 공격 하나를 피할 확률 (가죽 갑옷, 그림자 가죽 갑옷, 그림자 도적단) */
    public double evadeChance() {
        return valueOf(EquipmentTrait.EVASION) + valueOf(EquipmentTrait.SHADOW_STEP) + fullOf(EquipmentSet.SHADOW);
    }

    /** @return 성벽 수비대: 더해지는 방어력 */
    public int defenseBonus() {
        return (int) firstOf(EquipmentSet.RAMPART);
    }

    /** @return 성벽 수비대: 방어 태세에서 받는 피해 배율 */
    public double guardDamageMultiplier() {
        return 1.0 - fullOf(EquipmentSet.RAMPART);
    }

    /** @return 판금: 강공으로 받는 피해 배율 */
    public double heavyDamageMultiplier() {
        return 1.0 - valueOf(EquipmentTrait.CUSHION);
    }

    /**
     * 턴마다 정해지는 받는 피해 배율 (사슬의 분산, 철모의 대비, 기사단 갑옷의 맹세, 천상 기사단).
     *
     * @param aliveEnemies 살아 있는 적의 수
     * @param turnsPassed  이번 전투에서 지나간 턴 수 (첫 턴이면 0)
     * @param currentHp    현재 HP
     * @param maxHp        최대 HP
     * @return 받는 피해 배율
     */
    public double damageTakenMultiplier(long aliveEnemies, int turnsPassed, int currentHp, int maxHp) {
        double multiplier = 1.0 - firstOf(EquipmentSet.HEAVENLY);
        if (aliveEnemies >= 2 || traits.contains(EquipmentTrait.DRAGON_SCALE)) multiplier *= 1.0 - valueOf(EquipmentTrait.SPREAD);
        if (turnsPassed < Math.max(1, (int) valueOf(EquipmentTrait.HALO))) multiplier *= 1.0 - valueOf(EquipmentTrait.BRACE);
        if (currentHp <= maxHp * EquipmentTrait.OATH_HP_RATIO) multiplier *= 1.0 - valueOf(EquipmentTrait.OATH);
        return multiplier;
    }

    /** @return 천옷: 방어 태세에서 더 줄어드는 쿨타임 턴 수 */
    public int guardCooldownTicks() {
        return (int) valueOf(EquipmentTrait.FOCUS);
    }

    /** @return 천상의 판금 갑옷: 방어 태세에서 회복하는 최대 HP 비율 */
    public double guardHealRatio() {
        return valueOf(EquipmentTrait.VEIL);
    }

    // 전투 뒤

    /** @return 두건: 전투에서 이겼을 때 회복하는 최대 HP 비율 */
    public double victoryHealRatio() {
        return valueOf(EquipmentTrait.MEDITATION);
    }

    /** @return 세트로 전투에서 이겼을 때 회복하는 최대 HP 비율 (순례자, 천상 기사단) */
    public double setVictoryHealRatio() {
        return firstOf(EquipmentSet.PILGRIM) + fullOf(EquipmentSet.HEAVENLY);
    }

    /** @return 순례자: 전투로 얻는 경험치 배율 */
    public double expMultiplier() {
        return 1.0 + fullOf(EquipmentSet.PILGRIM);
    }

    /** @return 전투로 얻는 골드 배율 (가죽 모자, 순례자) */
    public double goldMultiplier() {
        return 1.0 + valueOf(EquipmentTrait.SCAVENGE) + fullOf(EquipmentSet.PILGRIM);
    }

    /** @return 악마의 가면: 회복량 배율 */
    public double healingMultiplier() {
        return traits.contains(EquipmentTrait.CURSE) ? 1.0 - EquipmentTrait.CURSE_HEALING_LOSS : 1.0;
    }
}
