package com.renovandelve.sim;

import com.renovandelve.catalog.domain.skillentity.Target;
import com.renovandelve.game.dto.SkillInfoDTO;

import java.util.function.Predicate;

/**
 * 봇이 밀어붙이는 스킬 갈래. "어떤 조합으로 해도 클리어율이 기준 근처인가"를 재는 데 쓴다.
 * 갈래에 맞는 스킬을 먼저 고르고(원정 준비, 전리품, 상점), 대표 스킬이 있으면 그것부터 산다.
 * NONE은 예전처럼 위력만 본다.
 */
enum BotBuild {
    NONE(null, sk -> false),
    /** 헬파이어(전체 화상) + 화상 */
    HELLFIRE("헬파이어", sk -> sk.statusEffect() == 2),
    /** 헬파이어 하나만 들고 남은 예산을 가장 강한 무기에 (지인 피드백의 "헬파이어 + 공격력 강한 무기") */
    HELLFIRE_WEAPON("헬파이어", sk -> sk.statusEffect() == 2, true),
    /** 출혈 */
    BLEED(null, sk -> sk.statusEffect() == 1),
    /** 화상 (헬파이어 없이) */
    BURN(null, sk -> sk.statusEffect() == 2 && !"헬파이어".equals(sk.name())),
    /** 독 */
    POISON(null, sk -> sk.statusEffect() == 3),
    /** 기절 */
    STUN(null, sk -> sk.statusEffect() == 4),
    /** 상태이상 없는 전체 공격 */
    AOE(null, sk -> sk.statusEffect() == 0 && sk.target() == Target.EnemyAll),
    /** 상태이상 없는 단일 강타 */
    HEAVY(null, sk -> sk.statusEffect() == 0 && sk.target() == Target.EnemySingle && sk.cost() > 0);

    /** 대표 스킬 이름 (있으면 무엇보다 먼저 고른다) */
    final String signature;
    final Predicate<SkillInfoDTO> fits;
    /** 원정 준비에서 대표 스킬 하나만 사고 나머지를 무기에 쓴다 */
    final boolean weaponFirst;

    BotBuild(String signature, Predicate<SkillInfoDTO> fits) {
        this(signature, fits, false);
    }

    BotBuild(String signature, Predicate<SkillInfoDTO> fits, boolean weaponFirst) {
        this.signature = signature;
        this.fits = fits;
        this.weaponFirst = weaponFirst;
    }

    /** 스킬 점수에 더할 갈래 가중치 */
    double bonus(SkillInfoDTO skill) {
        if (this == NONE) return 0;
        if (signature != null && signature.equals(skill.name())) return 6;
        return fits.test(skill) ? 3 : 0;
    }
}
