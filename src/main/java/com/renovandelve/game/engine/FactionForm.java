package com.renovandelve.game.engine;

/**
 * 세력 변신. 단독 1위 세력의 가호가 {@link #FORM_TIER}단계에 닿으면 그 세력의 모습이 된다.
 *
 * 가호가 수치(공격 +%, 회복 %, 골드 +%)만 바꾸는 데 그쳐, 성향을 끝까지 몰아도 전투에서 누르는 버튼과 판단이 그대로였다.
 * 변신은 수치 대신 전투 규칙을 하나 더한다.
 *
 * 변신은 저장하지 않는다. {@link Alignment#form()}이 성향에서 계산하므로, 1위가 바뀌거나 동률이 되면 풀린다.
 */
public enum FactionForm {
    /** 천상화: 방어 태세가 반격이 된다 */
    SERAPH(Faction.HEAVEN, "천상화"),
    /** 마계화: HP를 써서 쿨타임을 무시한다 */
    FIEND(Faction.ABYSS, "마계화"),
    /** 각성: 적을 쓰러뜨린 기세로 한 번 더 움직인다 */
    AWAKENED(Faction.HUMAN, "각성");

    /** 변신에 필요한 가호 단계 */
    public static final int FORM_TIER = 2;
    /** 천상화: 방어 태세 중 공격해 온 적이 되돌려 받는 비율 (방어 전 피해 기준) */
    public static final double SERAPH_REFLECT_RATIO = 0.4;
    /** 마계화: 쿨타임이 남은 스킬을 쓸 때 치르는 HP (최대 HP 대비, 올림) */
    public static final double FIEND_BLOOD_PRICE_RATIO = 0.06;

    private final Faction faction;
    private final String label;

    FactionForm(Faction faction, String label) {
        this.faction = faction;
        this.label = label;
    }

    /** 이 모습을 주는 세력 */
    public Faction faction() {
        return faction;
    }

    /** 화면에 보일 이름 */
    public String label() {
        return label;
    }

    /** 화면과 안내자에게 보여 줄 규칙 설명. 수치는 상수에서 만든다 */
    public String rule() {
        return switch (this) {
            case SERAPH -> "방어 태세 중 나를 공격한 적은 그 공격 피해의 %d%%를 되돌려 받는다"
                    .formatted(Math.round(SERAPH_REFLECT_RATIO * 100));
            case FIEND -> "쿨타임이 남은 스킬도 최대 HP의 %d%%를 치르고 쓸 수 있다"
                    .formatted(Math.round(FIEND_BLOOD_PRICE_RATIO * 100));
            case AWAKENED -> "HP가 절반 이하일 때 적을 쓰러뜨리면 적이 반격하기 전에 한 번 더 행동한다 (전투마다 한 번)";
        };
    }

    /**
     * 세력에 해당하는 모습.
     *
     * @param faction 세력
     * @return 모습
     */
    public static FactionForm of(Faction faction) {
        return switch (faction) {
            case HEAVEN -> SERAPH;
            case ABYSS -> FIEND;
            case HUMAN -> AWAKENED;
        };
    }

    /**
     * 마계화의 피의 대가.
     *
     * @param maxHp 최대 HP
     * @return 치를 HP (1 이상)
     */
    public static int bloodPrice(int maxHp) {
        return Math.max(1, (int) Math.ceil(maxHp * FIEND_BLOOD_PRICE_RATIO));
    }
}
