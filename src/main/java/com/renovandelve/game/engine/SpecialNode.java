package com.renovandelve.game.engine;

/**
 * 세력별 특수 노드. 조우 노드에서 가끔 서버가 선택지를 이 노드로 바꿔 끼운다(악마의 계약서와 같은 방식).
 *
 * 노드가 전투, 조우, 상점뿐이고 조우 결과도 세력별로 정해져 있어 몇 판 하면 다 읽혔다.
 * 특수 노드는 "이번엔 뭐지?"를 만든다. 결과는 선택 전에 굴려 세션에 숨기고, 장면 문구는 서버가 쓴다.
 */
public enum SpecialNode {
    /** 마계의 도박장: 금화나 피를 건다 */
    GAMBLE("마계의 도박장",
            "붉은 등불 아래 주사위가 구른다. 뿔 달린 딜러가 빈자리를 가리키며 웃는다. 판돈은 금화여도, 피여도 좋다고 한다."),
    /** 천상의 제단: 무언가를 바치고 회복을 받는다 */
    ALTAR("천상의 제단",
            "무너진 회랑 끝에 흰 제단이 서 있다. 제단 위로 빛이 고여 있고, 비어 있는 접시가 헌물을 기다린다."),
    /** 숨겨진 방: 변신한 자에게만 보이는 보물 방 */
    HIDDEN_ROOM("숨겨진 방",
            "벽의 문양이 당신의 모습에 반응해 갈라진다. 먼지 쌓인 방 안, 받침대 위에 유물 두 점이 놓여 있다.");

    /** 조우 노드(계약서가 나오지 않은 경우)에서 특수 노드가 나올 확률 */
    public static final double OFFER_CHANCE = 0.30;
    /** 도박에서 이길 확률 */
    public static final double GAMBLE_WIN_CHANCE = 0.5;
    /** 금화를 걸려면 가져야 하는 최소 골드 */
    public static final int MIN_GOLD_BET = 10;
    /** 피를 걸 때 잃는 HP (최대 HP 비율, 올림) */
    public static final double BLOOD_BET_RATIO = 0.15;
    /** 제단에 유물을 바치면 오르는 최대 HP */
    public static final int ALTAR_MAX_HP = 15;
    /** 숨겨진 방에 놓인 유물 수 */
    public static final int HIDDEN_ROOM_RELICS = 2;

    private final String label;
    private final String scene;

    SpecialNode(String label, String scene) {
        this.label = label;
        this.scene = scene;
    }

    /**
     * 노드 종류 이름으로 특수 노드를 찾는다.
     *
     * @param nodeType 노드 종류 (null 허용)
     * @return 특수 노드, 아니면 null (전투·조우·계약서)
     */
    public static SpecialNode find(String nodeType) {
        for (SpecialNode node : values()) {
            if (node.name().equals(nodeType)) return node;
        }
        return null;
    }

    /** @return 화면 이름 */
    public String label() {
        return label;
    }

    /** @return 장면 문구 */
    public String scene() {
        return scene;
    }

    /**
     * 도박장의 금화 판돈. 스테이지가 깊을수록 크고, 가진 골드를 넘지 않는다.
     *
     * @param stage 스테이지
     * @param gold  가진 골드
     * @return 판돈
     */
    public static int gambleBet(int stage, int gold) {
        return Math.min(gold, 30 + stage * 20);
    }

    /**
     * 도박장에서 피를 걸 때 잃는 HP.
     *
     * @param maxHp 최대 HP
     * @return 잃는 HP
     */
    public static int bloodBet(int maxHp) {
        return (int) Math.ceil(maxHp * BLOOD_BET_RATIO);
    }

    /**
     * 제단에 바치는 금화.
     *
     * @param stage 스테이지
     * @return 바칠 골드
     */
    public static int altarCost(int stage) {
        return 30 + stage * 15;
    }
}
