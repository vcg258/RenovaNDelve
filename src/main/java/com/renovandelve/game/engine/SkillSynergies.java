package com.renovandelve.game.engine;

import com.renovandelve.catalog.domain.skillentity.SkillEntity;
import com.renovandelve.catalog.domain.skillentity.Target;
import lombok.Getter;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 보유 스킬 조합 -> 전투 패시브 효과 해석기. (유물 쪽의 {@link RelicEffects}와 짝을 이룬다)
 *
 * 스킬 이름이 아니라 스킬의 성질(상태이상 종류, 대상, 계수)로 판정한다.
 * 그래서 스킬이 추가되거나 이름이 바뀌어도 조합 규칙은 그대로 동작한다.
 * 슬롯이 8개로 한정돼 있으므로, 어떤 스킬을 버리고 무엇을 남길지가 조합 선택이 된다.
 */
@Getter
public class SkillSynergies {
    private static final BigDecimal HEAVY_HIT_COEFFICIENT = BigDecimal.valueOf(1.5);

    /** 조합이 하나도 없는 상태 */
    public static final SkillSynergies NONE = new SkillSynergies();

    private double bleedMultiplierBonus = 0.0;   // 피의 연계: 출혈 피해 배율에 더해진다
    private int extraBurnStacks = 0;             // 번지는 불길
    private int extraPoisonStacks = 0;           // 상처에 스민 독
    private double areaDamageMultiplier = 1.0;   // 휩쓸기: 전체 공격 스킬의 피해
    private double heavyIntentMultiplier = 1.0;  // 빈틈 찌르기: 강공을 준비 중인 적에게 주는 피해
    private double afflictedMultiplier = 1.0;    // 재앙의 조율: 상태이상이 걸린 적에게 주는 피해
    private final List<String> activeSynergies = new ArrayList<>();

    /** 조합 이름. 전투 기록이 어떤 조합이 들어갔는지 이름으로 알린다 */
    public static final String BLEED_CHAIN = "피의 연계";
    private static final String SPREADING_FIRE = "번지는 불길";
    private static final String POISONED_WOUND = "상처에 스민 독";
    private static final String SWEEP = "휩쓸기";
    private static final String OPENING = "빈틈 찌르기";
    private static final String CALAMITY = "재앙의 조율";

    /**
     * 보유 스킬의 성질(상태이상·대상·계수)로 발동하는 조합 시너지를 계산한다.
     *
     * @param skills 보유 스킬 (null이면 시너지 없음)
     * @return 발동한 시너지
     */
    public static SkillSynergies of(Collection<SkillEntity> skills) {
        SkillSynergies synergies = new SkillSynergies();
        if (skills == null) return synergies;

        int bleed = 0, burn = 0, poison = 0, stun = 0, area = 0, heavy = 0;
        Set<StatusEffect> statusKinds = EnumSet.noneOf(StatusEffect.class);
        for (SkillEntity skill : skills) {
            if (skill == null) continue;
            StatusEffect effect = StatusEffect.ofCode(skill.getStatusEffect());
            if (effect != null) {
                statusKinds.add(effect);
                switch (effect) {
                    case BLEED -> bleed++;
                    case BURN -> burn++;
                    case POISON -> poison++;
                    case STUN -> stun++;
                }
            }
            if (skill.getTarget() == Target.EnemyAll) area++;
            if (skill.getCoefficient() != null && skill.getCoefficient().compareTo(HEAVY_HIT_COEFFICIENT) >= 0) heavy++;
        }

        if (bleed >= 2) {
            synergies.bleedMultiplierBonus += 0.5;
            synergies.activeSynergies.add(BLEED_CHAIN + " — 출혈 피해 +50% (출혈 스킬 2개 이상)");
        }
        if (burn >= 2) {
            synergies.extraBurnStacks += 1;
            synergies.activeSynergies.add(SPREADING_FIRE + " — 화상을 걸 때 1스택 추가 (화상 스킬 2개 이상)");
        }
        if (poison >= 1 && bleed >= 1) {
            synergies.extraPoisonStacks += 1;
            synergies.activeSynergies.add(POISONED_WOUND + " — 독을 걸 때 1스택 추가 (독 스킬 + 출혈 스킬)");
        }
        if (area >= 2) {
            synergies.areaDamageMultiplier += 0.10;
            synergies.activeSynergies.add(SWEEP + " — 전체 공격 스킬 피해 +10% (전체 공격 스킬 2개 이상)");
        }
        if (stun >= 1 && heavy >= 1) {
            synergies.heavyIntentMultiplier += 0.25;
            synergies.activeSynergies.add(OPENING + " — 강공을 준비 중인 적에게 주는 피해 +25% (기절 스킬 + 계수 150% 이상 스킬)");
        }
        if (statusKinds.size() >= 3) {
            synergies.afflictedMultiplier += 0.15;
            synergies.activeSynergies.add(CALAMITY + " — 상태이상이 걸린 적에게 주는 피해 +15% (서로 다른 상태이상 스킬 3종 이상)");
        }
        return synergies;
    }

    /**
     * 이 스킬을 새로 배우면 켜지는 조합. 상점과 전리품이 고르기 전에 보여 준다.
     *
     * @param owned     보유 스킬
     * @param candidate 배우려는 스킬
     * @return 새로 켜지는 조합 설명 (이미 가진 스킬이면 빈 목록)
     */
    public static List<String> gainedBy(List<SkillEntity> owned, SkillEntity candidate) {
        if (owned.stream().anyMatch(skill -> Objects.equals(skill.getSkillId(), candidate.getSkillId()))) return List.of();
        List<SkillEntity> learned = new ArrayList<>(owned);
        learned.add(candidate);
        List<String> gained = new ArrayList<>(of(learned).activeSynergies);
        gained.removeAll(of(owned).activeSynergies);
        return gained;
    }

    /**
     * 이 스킬을 버리면 꺼지는 조합. 스킬 정리 창이 고르기 전에 보여 준다.
     *
     * @param owned   보유 스킬
     * @param dropped 버리려는 스킬
     * @return 꺼지는 조합 설명
     */
    public static List<String> lostBy(List<SkillEntity> owned, SkillEntity dropped) {
        return lostBySwap(owned, dropped, null);
    }

    /**
     * 이 스킬을 버리고 새 스킬을 배우면 꺼지는 조합. 새 스킬이 조건을 이어 채우는 조합은 꺼지지 않는다.
     *
     * @param owned   보유 스킬
     * @param dropped 버리려는 스킬
     * @param learned 새로 배울 스킬 (버리기만 하면 null)
     * @return 꺼지는 조합 설명
     */
    public static List<String> lostBySwap(List<SkillEntity> owned, SkillEntity dropped, SkillEntity learned) {
        List<SkillEntity> after = new ArrayList<>(owned);
        after.removeIf(skill -> Objects.equals(skill.getSkillId(), dropped.getSkillId()));
        if (learned != null) after.add(learned);
        List<String> lost = new ArrayList<>(of(owned).activeSynergies);
        lost.removeAll(of(after).activeSynergies);
        return lost;
    }

    /** 이 스킬로 공격할 때의 피해 배율 (대상과 무관한 부분) */
    public double skillDamageMultiplier(SkillEntity skill) {
        return skill != null && skill.getTarget() == Target.EnemyAll ? areaDamageMultiplier : 1.0;
    }

    /** 대상의 상태에 따라 달라지는 피해 배율 */
    public double targetDamageMultiplier(SessionMonster target) {
        double multiplier = 1.0;
        if (heavyIntentMultiplier != 1.0 && MonsterIntent.HEAVY.equals(target.getIntent())) {
            multiplier *= heavyIntentMultiplier;
        }
        if (afflictedMultiplier != 1.0 && isAfflicted(target.getBuffs())) {
            multiplier *= afflictedMultiplier;
        }
        return multiplier;
    }

    /**
     * 대상의 상태 때문에 피해를 올린 조합의 이름 (전투 기록용).
     *
     * @param target 대상
     * @return 조합 이름을 쉼표로 이은 글, 없으면 빈 글
     */
    public String targetSynergyNames(SessionMonster target) {
        List<String> names = new ArrayList<>();
        if (heavyIntentMultiplier != 1.0 && MonsterIntent.HEAVY.equals(target.getIntent())) names.add(OPENING);
        if (afflictedMultiplier != 1.0 && isAfflicted(target.getBuffs())) names.add(CALAMITY);
        return String.join(", ", names);
    }

    /**
     * 스킬을 쓸 때 대상과 무관하게 들어가는 조합을 전투 기록 한 줄씩으로 알린다.
     *
     * @param skill 쓴 스킬
     * @return 기록 (들어간 조합이 없으면 빈 목록)
     */
    public List<String> useLogs(SkillEntity skill) {
        List<String> logs = new ArrayList<>();
        if (skillDamageMultiplier(skill) > 1.0) {
            logs.add("[%s] 전체 공격 피해 +%d%%".formatted(SWEEP, Math.round((areaDamageMultiplier - 1) * 100)));
        }
        StatusEffect effect = StatusEffect.ofCode(skill.getStatusEffect());
        if (extraStacks(effect) > 0) {
            logs.add("[%s] %s %d스택 추가".formatted(effect == StatusEffect.BURN ? SPREADING_FIRE : POISONED_WOUND,
                    effect.getLabel(), extraStacks(effect)));
        }
        return logs;
    }

    /**
     * 상태이상을 걸 때 추가로 얹는 스택.
     *
     * @param effect 상태이상 (null이면 상태이상 없는 스킬)
     * @return 추가 스택
     */
    public int extraStacks(StatusEffect effect) {
        if (effect == null) return 0;
        return switch (effect) {
            case BURN -> extraBurnStacks;
            case POISON -> extraPoisonStacks;
            default -> 0;
        };
    }

    /**
     * 상태이상이 하나라도 걸려 있는지 확인한다.
     *
     * @param buffs 몬스터의 상태이상 스택
     * @return 걸려 있으면 true
     */
    private static boolean isAfflicted(Map<String, Integer> buffs) {
        return buffs != null && buffs.values().stream().anyMatch(stack -> stack != null && stack > 0);
    }
}
