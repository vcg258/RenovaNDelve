package com.renovandelve.game.service;

import com.renovandelve.game.dto.response.BattleKeywordDTO;
import com.renovandelve.game.domain.GameSkillSlotEntity;
import com.renovandelve.catalog.domain.skillentity.SkillEntity;
import com.renovandelve.game.engine.EquipmentEffects;
import com.renovandelve.game.engine.RelicEffects;
import com.renovandelve.game.engine.SessionMonster;
import com.renovandelve.game.engine.SkillSynergies;

import java.util.List;

/**
 * 전투 수치 계산 전담 (상태 없는 순수 로직).
 * 몬스터 상태는 Redis의 GameSession이 단일 소유하며, 이 서비스는 그 위에서 계산만 수행한다.
 */
public interface BattleService {

    /**
     * 플레이어 스킬 공격 적용
     * @param skill 사용 스킬
     * @param attack 플레이어 총 공격력 (임시 버프 / 유물 반영 전 기본값)
     * @param critChance 치명타 확률 (0.0 ~ 1.0)
     * @param damageMultiplier 유물 등으로 인한 스킬 피해 배율
     * @param bleedMultiplier 출혈 피해 배율
     * @param targets 대상 몬스터
     * @param log 전투 로그 수집기
     */
    void applyPlayerAttack(SkillEntity skill, int attack, double critChance, double damageMultiplier,
                           double bleedMultiplier,
                           List<SessionMonster> targets, List<String> log);

    /**
     * 플레이어 스킬 공격 적용 (스킬 조합 시너지 포함).
     * @param relics 유물 효과 중 대상과 치명타에 따라 달라지는 것
     * @param synergies 보유 스킬 조합 효과: 대상 상태에 따른 피해 배율 (강공 준비 중 / 상태이상)
     */
    void applyPlayerAttack(SkillEntity skill, int attack, double critChance, double damageMultiplier,
                           double bleedMultiplier, RelicEffects relics, SkillSynergies synergies,
                           EquipmentEffects equipment, List<SessionMonster> targets, List<String> log);

    /**
     * 스킬의 상태이상 부여
     */
    void applyStatusEffect(SkillEntity skill, List<SessionMonster> targets, List<String> log);

    /**
     * 스킬의 상태이상 부여 (스킬 조합 시너지로 얹는 추가 스택 포함)
     */
    void applyStatusEffect(SkillEntity skill, int extraStacks, List<SessionMonster> targets, List<String> log);

    /**
     * 턴 종료 도트 피해 (화상 / 독)
     */
    void applyDotDamage(List<SessionMonster> monsters, List<String> log);

    /**
     * 천상화 반사: 이번 턴에 공격해 올 적(살아 있고, 기절하지 않았고, 방어 예고가 아닌 적)에게
     * 방어 전 피해의 일정 비율을 되돌린다. 공격 단계({@link #monsterAttackDamage}) 전에 부른다.
     * 반사로 쓰러진 적은 공격하지 못한다.
     *
     * @param monsters      몬스터
     * @param defense       플레이어 방어력
     * @param flatReduction 유물로 줄어드는 고정 피해
     * @param ratio         되돌리는 비율
     * @param log           전투 기록
     * @return 되돌린 피해 합
     */
    int reflectGuardedAttacks(List<SessionMonster> monsters, int defense, int flatReduction, double ratio,
                              List<String> log);

    /**
     * 몬스터 일제 행동 -> 플레이어가 받는 총 피해량.
     * 각 몬스터는 예고된 행동(intent)대로 움직인다: 공격 / 강공(피해 1.6배) / 방어 태세(공격하지 않음)
     * @param defense 플레이어 총 방어력
     * @param flatReduction 유물로 인한 고정 피해 감소
     * @param incomingMultiplier 플레이어가 받는 피해 배율 (방어 태세 중이면 1.0 미만)
     */
    int monsterAttackDamage(List<SessionMonster> monsters, int defense, int flatReduction,
                            EquipmentEffects equipment, double incomingMultiplier, List<String> log);

    /**
     * 심연의 철퇴의 여진. 단일 공격으로 준 피해의 일부가 맞지 않은 적에게 번진다 (방어 무시).
     *
     * @param targets  직접 맞은 대상
     * @param monsters 전투 중인 모든 몬스터
     * @param dealt    직접 준 피해
     * @param ratio    번지는 비율
     * @param log      전투 기록
     */
    void applyAftershock(List<SessionMonster> targets, List<SessionMonster> monsters, int dealt, double ratio,
                         List<String> log);

    /**
     * 다음 턴 행동 예고 결정. 전투 시작 시와 몬스터 턴이 끝날 때마다 호출한다.
     */
    void rollIntents(List<SessionMonster> monsters);

    /**
     * 보스 격노: HP가 절반 이하로 떨어지면 1회에 한해 공격력이 상승한다.
     */
    void applyEnrage(List<SessionMonster> monsters, List<String> log);

    /**
     * 몬스터 전멸 판정
     */
    boolean isAllMonsterDead(List<SessionMonster> monsters);

    /**
     * 쿨타임 갱신 (사용 스킬은 쿨타임 부여, 나머지는 1 감소)
     * @param cooldownReduction 유물로 인한 쿨타임 감소량
     */
    void updateCoolTimes(List<GameSkillSlotEntity> slots, Long usedSlotId, int cooldownReduction);

    /**
     * 모든 스킬의 쿨타임을 n턴만큼 줄인다 (숨 고르기). 유물의 쿨타임 감소는 스킬을 쓴 직후에만 작용하므로 여기서는 쓰지 않는다.
     *
     * @param slots 스킬 슬롯
     * @param turns 줄일 턴 수
     */
    void tickCooldowns(List<GameSkillSlotEntity> slots, int turns);

    /**
     * 전투 키워드(상태이상, 격노) 설명. 화면과 AI 도구가 규칙 설명을 따로 적지 않도록 서버가 내려준다.
     *
     * @return 키워드 목록
     */
    List<BattleKeywordDTO> keywords();
}
