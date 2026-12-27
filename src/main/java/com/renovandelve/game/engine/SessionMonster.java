package com.renovandelve.game.engine;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 전투 세션 내 몬스터 상태 (Redis 저장).
 * key = 세션 내 식별자 (동일 몬스터가 여러 마리 나올 수 있으므로 monsterId와 별개)
 */
@Data
@NoArgsConstructor
public class SessionMonster {
    private int key;
    private Long monsterId;
    private String name;
    private short monsterType; // 0 일반 / 1 엘리트 / 2 보스
    private int maxHp;
    private int currentHp;
    private int atk;
    private int def;
    private int scoreReward;
    private String description;
    private Map<String, Integer> buffs = new HashMap<>(); // BLEED/BURN/POISON/STUN -> 스택
    private String intent;    // 이번 턴에 할 행동 예고 (ATTACK / HEAVY / GUARD). 플레이어에게 공개된다
    private boolean enraged;  // 보스 격노 여부 (HP 50% 이하에서 1회 발동)
    private List<String> moves = new ArrayList<>(); // 공격할 때 외치는 기술 이름 (망령은 전생의 스킬). 비어 있으면 "공격"

    /**
     * 아직 살아 있는지 확인한다.
     *
     * @return 현재 HP가 0보다 크면 true
     */
    public boolean isAlive() {
        return currentHp > 0;
    }

    /**
     * 피해를 준다. HP는 0 아래로 내려가지 않고, 음수 피해는 무시한다.
     *
     * @param amount 피해량
     */
    public void damage(int amount) {
        this.currentHp = Math.max(0, this.currentHp - Math.max(0, amount));
    }

    /**
     * 전투를 시작하기 전에 최대 HP를 배율만큼 바꾸고 가득 채운다.
     *
     * @param multiplier 배율
     */
    public void scaleHp(double multiplier) {
        this.maxHp = Math.max(1, (int) Math.round(maxHp * multiplier));
        this.currentHp = this.maxHp;
    }

    /**
     * 공격력을 배율만큼 바꾼다. 1 아래로는 내려가지 않는다.
     *
     * @param multiplier 배율
     */
    public void scaleAttack(double multiplier) {
        this.atk = Math.max(1, (int) Math.round(atk * multiplier));
    }

    /**
     * 격노한다.
     *
     * @param attackMultiplier 공격력 배율
     */
    public void enrage(double attackMultiplier) {
        this.enraged = true;
        scaleAttack(attackMultiplier);
    }
}
