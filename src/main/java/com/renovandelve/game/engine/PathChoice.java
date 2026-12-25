package com.renovandelve.game.engine;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 갈림길 선택. 다음 노드로 전진할 때 플레이어가 위험과 보상의 균형을 직접 고른다.
 *
 * AI는 여전히 "무엇이 나오는지(서사, 몬스터 종류)"만 정하고,
 * 길 선택은 서버가 부여하는 수치(적 강도, 보상 배율)에만 영향을 준다.
 * -> 서사/수치 분리 원칙과 비동기 프리페치를 그대로 유지하면서 선택지를 추가할 수 있다.
 */
@Getter
@RequiredArgsConstructor
public enum PathChoice {
    /** 정면 돌파: 기본값 */
    SAFE("정면으로 난 길", 1.0, 1.0, 0, false),
    /** 위험한 길: 적 HP·공격력 +25%, 점수·골드 +50%, 유물 보상 후보 +1 */
    DANGER("위험한 길", 1.10, 1.5, 1, false), // v0.9.0: 적 +25%는 보상보다 훨씬 무거웠다 (시뮬레이션 클리어율 0%)
    /** 은밀한 길: 기습으로 적 전원이 첫 턴 행동 불가, 대신 점수·골드·경험치 -20% */
    AMBUSH("은밀한 길", 1.0, 0.8, 0, true); // 플레이어 피드백: -30%는 기습 한 번에 비해 대가가 너무 컸다

    /** 갈림길 이름 */
    private final String title;
    /** 적 HP·공격력 배율 (위험한 길 1.10) */
    private final double enemyMultiplier;
    /** 승리 시 점수·골드·경험치 배율 (위험한 길 1.5, 은밀한 길 0.8) */
    private final double rewardMultiplier;
    /** 승리 시 늘어나는 유물 후보 수 (위험한 길 +1) */
    private final int bonusRelicOptions;
    /** 기습 여부. 은밀한 길이면 적 전원이 첫 턴에 기절한다 */
    private final boolean ambush;

    /** 전투에 들어설 때 화면에 띄우는 한 줄: 이 길이 이번 전투에서 무엇을 바꿨는가. 기본 길은 null */
    public String battleNote() {
        return switch (this) {
            case SAFE -> null;
            case DANGER -> "위험한 길 — 적 HP·공격력 +10% 적용됨 · 승리 시 점수·골드·경험치 +50%, 유물 후보 +1";
            case AMBUSH -> "그림자를 타고 먼저 덮쳤다. 적은 첫 턴에 움직이지 못한다. 서둘러 빠져나가야 해서 이번 전투의 점수·골드·경험치가 20% 줄어든다";
        };
    }

    /** 승리 로그에 붙이는 한 줄: 이 길이 보상을 어떻게 바꿨는가. 기본 길은 null */
    public String rewardNote() {
        return switch (this) {
            case SAFE -> null;
            case DANGER -> "위험한 길을 뚫었다: 점수·골드·경험치 +50%, 유물 후보 +1 (위 수치에 반영됨)";
            case AMBUSH -> "서둘러 빠져나오느라 전리품 일부를 두고 왔다: 점수·골드·경험치 -20% (위 수치에 반영됨)";
        };
    }

    /** 알 수 없는 값이나 null은 기본 길로 처리한다 (클라이언트 입력을 신뢰하지 않는다) */
    public static PathChoice parse(String value) {
        if (value == null || value.isBlank()) return SAFE;
        try {
            return valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return SAFE;
        }
    }
}
