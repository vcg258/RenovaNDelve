package com.renovandelve.game.engine;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import com.renovandelve.global.exception.BusinessException;
import com.renovandelve.global.exception.ErrorCode;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 출신: 원정 준비에서 고르는 시작 캐릭터. 방랑자 말고는 결말을 보면 열린다.
 *
 * 결말 4종이 다음 원정의 해금 목표가 되도록 한 장치다. 세력 출신은 그 세력 성향을 안고 시작해
 * 변신(가호 2단계)까지의 거리가 짧다. 해금은 저장하지 않고 클리어한 원정의 성향에서 계산한다.
 */
@Getter
@RequiredArgsConstructor
public enum Origin {
    WANDERER("방랑자", null, false, 0, 0, 0, 0),
    PALADIN("성기사", Faction.HEAVEN, false, 15, -2, 0, 0),
    WARLOCK("계약자", Faction.ABYSS, false, -10, 3, 0, 0),
    MERCENARY("용병", Faction.HUMAN, false, 0, 0, 120, 0),
    PILGRIM("새벽의 순례자", null, true, 0, 0, 0, 150);

    /** 세력 출신이 안고 시작하는 성향 */
    public static final int STARTING_AFFINITY = 2;

    /** 이름 */
    private final String label;
    /** 안고 시작하는 성향의 세력, 없으면 null */
    private final Faction faction;
    private final boolean neutralEnding;
    /** 최대 HP 변화 */
    private final int maxHpDelta;
    /** 공격력 변화 */
    private final int attackDelta;
    /** 시작 골드 추가분 */
    private final int goldBonus;
    /** 원정 준비 예산 추가분 */
    private final int budgetBonus;

    /**
     * 요청의 출신 코드를 읽는다. 비어 있으면 방랑자.
     *
     * @param code 출신 코드 (null 허용)
     * @return 출신
     * @throws BusinessException 알 수 없는 코드
     */
    public static Origin from(String code) {
        if (code == null || code.isBlank()) {
            return WANDERER;
        }
        try {
            return Origin.valueOf(code);
        } catch (IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.UNKNOWN_ORIGIN, code);
        }
    }

    /**
     * 이 출신이 열렸는지. 세력 출신은 그 세력에 기운 채 맞은 결말, 순례자는 어느 쪽에도 기울지 않은 결말이 필요하다.
     *
     * @param factionEndings 클리어할 때 단독 1위였던 세력들
     * @param neutralEnding  어느 쪽에도 기울지 않은 채 클리어한 적이 있는지
     * @return 열렸으면 true
     */
    public boolean unlocked(Set<Faction> factionEndings, boolean neutralEnding) {
        if (faction != null) {
            return factionEndings.contains(faction);
        }
        return !this.neutralEnding || neutralEnding;
    }

    /**
     * 여는 조건 문구 (잠겨 있을 때 화면이 보여 준다).
     *
     * @return 조건 문구, 방랑자는 null
     */
    public String condition() {
        if (faction != null) {
            return faction.getLabel() + "에 기운 채 결말을 맞으면 열린다";
        }
        return neutralEnding ? "어느 쪽에도 기울지 않은 채 결말을 맞으면 열린다" : null;
    }

    /**
     * 시작할 때 바뀌는 것 (상수에서 만든다).
     *
     * @return 효과 문구
     */
    public String effect() {
        List<String> parts = new ArrayList<>();
        if (faction != null) {
            parts.add(faction.getLabel() + " 성향 " + STARTING_AFFINITY);
        }
        if (maxHpDelta != 0) {
            parts.add("최대 HP " + signed(maxHpDelta));
        }
        if (attackDelta != 0) {
            parts.add("공격 " + signed(attackDelta));
        }
        if (goldBonus != 0) {
            parts.add("골드 " + signed(goldBonus));
        }
        if (budgetBonus != 0) {
            parts.add("원정 준비 포인트 " + signed(budgetBonus));
        }
        return parts.isEmpty() ? "시작할 때 바뀌는 것이 없다" : String.join(", ", parts);
    }

    private static String signed(int value) {
        return value > 0 ? "+" + value : String.valueOf(value);
    }
}
