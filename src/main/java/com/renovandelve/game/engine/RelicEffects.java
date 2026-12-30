package com.renovandelve.game.engine;

import com.renovandelve.catalog.domain.skillentity.SkillEntity;
import com.renovandelve.catalog.domain.skillentity.Target;
import lombok.Getter;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 보유 유물 이름 -> 전투/보상 패시브 효과 해석기.
 *
 * 1) 단일 유물 효과를 먼저 적용하고,
 * 2) 특정 유물 "조합"이 모이면 추가 시너지가 발동한다.
 *    (시너지 목록은 StatusDTO.relicSynergies로 클라이언트에 노출)
 */
@Getter
public class RelicEffects {
    private double goldMultiplier = 1.0;        // 행운의 반지
    private double skillDamageMultiplier = 1.0; // 마력 증폭 수정
    private double bleedMultiplier = 1.0;       // 핏빛 반지
    private double attackMultiplier = 1.0;      // 심연의 핵
    private int flatDamageReduction = 0;        // 수호자의 문장
    private int defenseBonus = 0;               // 심연의 핵
    private int cooldownReduction = 0;          // 고대의 부적
    private double critBonus = 0.0;             // 사냥꾼의 눈
    private int critBleedStacks = 0;            // [시너지] 치명타 시 출혈 부여, 마왕의 눈
    private int victoryHeal = 0;                // 순례자의 묵주, 천사의 부적: 전투에서 이길 때 회복하는 HP
    private double expMultiplier = 1.0;         // 견습 학자의 수정, 왕관의 파편
    private double shopDiscount = 0.0;          // 상인의 반지: 상점 가격 할인율 (최대 50%)
    private double critDamageBonus = 0.0;       // 심판의 깃털: 치명타 피해에 더해지는 배율
    private double openingBonus = 0.0;          // 출정의 뿔피리: 전투 첫 턴 피해
    private double basicBonus = 0.0;            // 닳은 칼자루: 기본 공격 피해
    private double areaBonus = 0.0;             // 성가대의 종: 전체 공격 피해
    private double finisherBonus = 0.0;         // 망나니의 동전: HP가 적은 적에게 주는 피해
    private double strongEnemyBonus = 0.0;      // 용살자의 증표: 엘리트와 보스에게 주는 피해
    private double woundedAttackBonus = 0.0;    // 부러진 맹세: HP가 절반 이하일 때 공격력
    private int extraBurnStacks = 0;            // 꺼지지 않는 불씨
    private int extraPoisonStacks = 0;          // 독사의 이빨
    private final List<String> activeSynergies = new ArrayList<>();

    /** 상점 할인 상한 */
    public static final double MAX_SHOP_DISCOUNT = 0.5;
    /** 망나니의 동전이 켜지는 적의 HP 비율 */
    static final double FINISHER_HP_RATIO = 0.30;
    /** 부러진 맹세가 켜지는 내 HP 비율 */
    static final double WOUNDED_HP_RATIO = 0.50;

    /** 유물이 없는 상태 */
    public static final RelicEffects NONE = new RelicEffects();

    /**
     * 이 유물을 새로 얻으면 켜지는 조합. 상점과 전리품이 고르기 전에 보여 준다.
     *
     * @param owned     보유 유물 이름
     * @param candidate 얻으려는 유물 이름
     * @return 새로 켜지는 조합 설명
     */
    public static List<String> gainedBy(List<String> owned, String candidate) {
        List<String> taken = new ArrayList<>(owned);
        taken.add(candidate);
        List<String> gained = new ArrayList<>(of(taken).activeSynergies);
        gained.removeAll(of(owned).activeSynergies);
        return gained;
    }

    /**
     * 보유 유물 이름으로 효과와 조합 시너지를 계산한다.
     *
     * @param relicNames 보유 유물 이름 (null이면 효과 없음)
     * @return 합산된 효과
     */
    public static RelicEffects of(Collection<String> relicNames) {
        RelicEffects effects = new RelicEffects();
        if (relicNames == null) return effects;

        Set<String> owned = new HashSet<>();
        for (String name : relicNames) {
            if (name != null) owned.add(name);
        }

        // 단일 유물 효과
        for (String name : owned) {
            switch (name) {
                case "행운의 반지" -> effects.goldMultiplier += 0.25;
                case "마력 증폭 수정" -> effects.skillDamageMultiplier += 0.15;
                case "핏빛 반지" -> effects.bleedMultiplier += 0.5;
                case "수호자의 문장" -> effects.flatDamageReduction += 2;
                case "심연의 핵" -> {
                    effects.attackMultiplier += 0.10;
                    effects.defenseBonus += 2;
                }
                case "고대의 부적" -> effects.cooldownReduction += 1;
                case "사냥꾼의 눈" -> effects.critBonus += 0.10;
                case "순례자의 묵주" -> effects.victoryHeal += 6;
                case "견습 학자의 수정" -> effects.expMultiplier += 0.20;
                case "수비대의 문장" -> effects.defenseBonus += 2;
                case "상인의 반지" -> effects.shopDiscount += 0.15;
                case "결의의 반지" -> effects.attackMultiplier += 0.08;
                case "천사의 부적" -> {
                    effects.victoryHeal += 12;
                    effects.flatDamageReduction += 1;
                }
                case "마왕의 눈" -> {
                    effects.critBonus += 0.15;
                    effects.critBleedStacks += 1;
                }
                case "왕관의 파편" -> {
                    effects.goldMultiplier += 0.25;
                    effects.expMultiplier += 0.25;
                }
                case "출정의 뿔피리" -> effects.openingBonus += 0.30;
                case "닳은 칼자루" -> effects.basicBonus += 0.30;
                case "독사의 이빨" -> effects.extraPoisonStacks += 1;
                case "망나니의 동전" -> effects.finisherBonus += 0.25;
                case "용살자의 증표" -> effects.strongEnemyBonus += 0.12;
                case "꺼지지 않는 불씨" -> effects.extraBurnStacks += 1;
                case "성가대의 종" -> effects.areaBonus += 0.15;
                case "부러진 맹세" -> {
                    effects.woundedAttackBonus += 0.20;
                    effects.flatDamageReduction += 2;
                }
                case "심판의 깃털" -> effects.critDamageBonus += 0.40;
                default -> { /* 효과 미구현 유물은 점수용 소장품 */ }
            }
        }

        // 조합 시너지
        // 피의 사냥: 치명타가 상처를 찢어 출혈을 남긴다
        if (owned.contains("핏빛 반지") && owned.contains("사냥꾼의 눈")) {
            effects.critBleedStacks += 2;
            effects.activeSynergies.add("피의 사냥 — 치명타 시 출혈 2스택 부여 (핏빛 반지 + 사냥꾼의 눈)");
        }
        // 비전 순환: 증폭된 마력이 부적을 타고 순환한다
        if (owned.contains("마력 증폭 수정") && owned.contains("고대의 부적")) {
            effects.skillDamageMultiplier += 0.10;
            effects.activeSynergies.add("비전 순환 — 스킬 피해 추가 +10% (마력 증폭 수정 + 고대의 부적)");
        }
        // 탐욕의 심연: 심연은 황금마저 집어삼킨다
        if (owned.contains("행운의 반지") && owned.contains("심연의 핵")) {
            effects.goldMultiplier += 0.25;
            effects.activeSynergies.add("탐욕의 심연 — 골드 획득 추가 +25% (행운의 반지 + 심연의 핵)");
        }
        // 심연의 방벽: 어둠이 갑주가 되어 감싼다
        if (owned.contains("수호자의 문장") && owned.contains("심연의 핵")) {
            effects.flatDamageReduction += 2;
            effects.activeSynergies.add("심연의 방벽 — 받는 피해 추가 -2 (수호자의 문장 + 심연의 핵)");
        }
        // 매의 호흡: 숨을 고를 틈이 생기면 급소가 더 잘 보인다
        if (owned.contains("사냥꾼의 눈") && owned.contains("고대의 부적")) {
            effects.critBonus += 0.05;
            effects.activeSynergies.add("매의 호흡 — 치명타 확률 추가 +5% (사냥꾼의 눈 + 고대의 부적)");
        }
        // 피의 갈증: 심연이 흘린 피를 탐한다
        if (owned.contains("핏빛 반지") && owned.contains("심연의 핵")) {
            effects.bleedMultiplier += 0.25;
            effects.activeSynergies.add("피의 갈증 — 출혈 피해 추가 +25% (핏빛 반지 + 심연의 핵)");
        }
        // 수호의 맥박: 부적이 문장의 힘을 되풀이해 깨운다
        if (owned.contains("수호자의 문장") && owned.contains("고대의 부적")) {
            effects.defenseBonus += 2;
            effects.activeSynergies.add("수호의 맥박 — 방어력 추가 +2 (수호자의 문장 + 고대의 부적)");
        }
        // 황금 사냥: 값나가는 것부터 눈에 들어온다
        if (owned.contains("행운의 반지") && owned.contains("사냥꾼의 눈")) {
            effects.goldMultiplier += 0.10;
            effects.activeSynergies.add("황금 사냥 — 골드 획득 추가 +10% (행운의 반지 + 사냥꾼의 눈)");
        }
        // 순례의 끝: 기도가 닿은 자리마다 상처가 아문다
        if (owned.contains("순례자의 묵주") && owned.contains("천사의 부적")) {
            effects.victoryHeal += 6;
            effects.activeSynergies.add("순례의 끝 — 승리 시 회복 추가 +6 (순례자의 묵주 + 천사의 부적)");
        }
        // 흥정의 달인: 반지 두 개를 낀 손님에게 상인은 약하다
        if (owned.contains("상인의 반지") && owned.contains("행운의 반지")) {
            effects.shopDiscount += 0.10;
            effects.activeSynergies.add("흥정의 달인 — 상점 할인 추가 10% (상인의 반지 + 행운의 반지)");
        }
        // 피의 군주: 마왕의 눈이 흘린 피를 붉은 반지가 키운다
        if (owned.contains("마왕의 눈") && owned.contains("핏빛 반지")) {
            effects.bleedMultiplier += 0.25;
            effects.activeSynergies.add("피의 군주 — 출혈 피해 추가 +25% (마왕의 눈 + 핏빛 반지)");
        }
        // 맹독의 불씨: 독이 불에 타며 짙어진다
        if (owned.contains("독사의 이빨") && owned.contains("꺼지지 않는 불씨")) {
            effects.extraBurnStacks += 1;
            effects.extraPoisonStacks += 1;
            effects.activeSynergies.add("맹독의 불씨 — 화상과 독을 걸 때 1스택 더 추가 (독사의 이빨 + 꺼지지 않는 불씨)");
        }
        // 사형 집행: 큰 짐승일수록 마지막 한 칼이 무겁다
        if (owned.contains("망나니의 동전") && owned.contains("용살자의 증표")) {
            effects.finisherBonus += 0.15;
            effects.activeSynergies.add("사형 집행 — HP 30% 이하인 적에게 주는 피해 추가 +15% (망나니의 동전 + 용살자의 증표)");
        }
        // 선봉의 검: 뿔피리가 울리면 칼자루를 쥔 손이 먼저 나간다
        if (owned.contains("출정의 뿔피리") && owned.contains("닳은 칼자루")) {
            effects.openingBonus += 0.20;
            effects.activeSynergies.add("선봉의 검 — 전투 첫 턴 피해 추가 +20% (출정의 뿔피리 + 닳은 칼자루)");
        }
        // 심판의 눈: 깃털이 가리키는 곳을 사냥꾼의 눈이 읽는다
        if (owned.contains("심판의 깃털") && owned.contains("사냥꾼의 눈")) {
            effects.critBonus += 0.05;
            effects.activeSynergies.add("심판의 눈 — 치명타 확률 추가 +5% (심판의 깃털 + 사냥꾼의 눈)");
        }
        // 사신의 공명: 4종 이상의 유물이 공명하면 모든 능력이 미약하게 상승
        if (owned.size() >= 4) {
            effects.attackMultiplier += 0.05;
            effects.critBonus += 0.05;
            effects.activeSynergies.add("사신의 공명 — 유물 4개 이상: 공격력 +5%, 치명타 +5%");
        }

        effects.shopDiscount = Math.min(MAX_SHOP_DISCOUNT, effects.shopDiscount);
        return effects;
    }

    /**
     * 쓰는 스킬과 턴에 따라 정해지는 피해 배율 (출정의 뿔피리, 닳은 칼자루, 성가대의 종).
     *
     * @param skill     쓰는 스킬
     * @param firstTurn 전투 첫 턴이면 true
     * @return 피해 배율
     */
    public double skillMultiplier(SkillEntity skill, boolean firstTurn) {
        return 1.0 + (firstTurn ? openingBonus : 0.0) + (skill.isBasic() ? basicBonus : 0.0)
                + (skill.getTarget() == Target.EnemyAll ? areaBonus : 0.0);
    }

    /**
     * 대상에 따라 정해지는 피해 배율 (망나니의 동전, 용살자의 증표).
     *
     * @param target 대상
     * @return 피해 배율
     */
    public double targetMultiplier(SessionMonster target) {
        return 1.0 + (target.getCurrentHp() <= target.getMaxHp() * FINISHER_HP_RATIO ? finisherBonus : 0.0)
                + (target.getMonsterType() > 0 ? strongEnemyBonus : 0.0);
    }

    /**
     * 부러진 맹세: HP가 절반 이하일 때의 공격력 배율.
     *
     * @param currentHp 현재 HP
     * @param maxHp     최대 HP
     * @return 공격력 배율
     */
    public double woundedAttackMultiplier(int currentHp, int maxHp) {
        return currentHp <= maxHp * WOUNDED_HP_RATIO ? 1.0 + woundedAttackBonus : 1.0;
    }

    /**
     * 상태이상을 걸 때 얹는 스택 (꺼지지 않는 불씨, 독사의 이빨).
     *
     * @param effect 상태이상 (null이면 상태이상 없는 스킬)
     * @return 추가 스택
     */
    public int extraStacks(StatusEffect effect) {
        if (effect == StatusEffect.BURN) return extraBurnStacks;
        return effect == StatusEffect.POISON ? extraPoisonStacks : 0;
    }
}
