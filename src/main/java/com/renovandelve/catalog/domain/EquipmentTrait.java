package com.renovandelve.catalog.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 장비의 특색. 종류마다 하나씩 붙는 특성과, 영웅 장비에만 더 붙는 고유 효과가 있다.
 * 고유 효과는 장비 테이블의 {@code special_effect} 번호로 정한다 (0이면 없음).
 *
 * 수치는 여기 한곳에만 둔다. 화면 설명은 수치에서 만들어져 실제 효과와 어긋나지 않는다.
 * 설명 속 {@code {p}}는 수치의 백분율, {@code {n}}은 수치 그대로다.
 */
public enum EquipmentTrait {
    // ===== 무기 종류 =====
    /** 검 */
    FLOW("연계", 0.10, "직전에 쓴 스킬과 다른 스킬로 공격하면 피해 +{p}%"),
    /** 단검 */
    VITAL("급소", 0.15, "치명타 확률 +{p}%"),
    /** 둔기 */
    CRUSH("파쇄", 0.50, "적 방어력 {p}% 무시"),
    /** 지팡이 */
    AMPLIFY("증폭", 1, "출혈, 화상, 독을 걸 때 {n}스택 추가"),

    // ===== 갑옷 종류 =====
    /** 천옷 */
    FOCUS("집중", 1, "방어 태세를 취하면 모든 스킬 쿨타임이 {n}턴 더 줄어든다"),
    /** 가죽 */
    EVASION("회피", 0.15, "적의 공격을 {p}% 확률로 피한다"),
    /** 사슬 */
    SPREAD("분산", 0.15, "적이 둘 이상이면 받는 피해 -{p}%"),
    /** 판금 */
    CUSHION("완충", 0.20, "강공으로 받는 피해 -{p}%"),

    // ===== 투구 종류 =====
    /** 두건 */
    MEDITATION("명상", 0.04, "전투에서 이기면 최대 HP의 {p}% 회복"),
    /** 가죽 */
    SCAVENGE("눈썰미", 0.15, "전투로 얻는 골드 +{p}%"),
    /** 철모 */
    BRACE("대비", 0.30, "전투 첫 턴에 받는 피해 -{p}%"),
    /** 가면 */
    FRENZY("광기", 0.15, "HP가 절반 이하면 공격력 +{p}%"),

    // ===== 영웅 장비의 고유 효과 =====
    /** 정화의 대검 */
    PURGE(1, "정화", 0.03, "적을 쓰러뜨릴 때마다 최대 HP의 {p}% 회복"),
    /** 심연의 철퇴 */
    AFTERSHOCK(2, "여진", 0.25, "단일 공격 피해의 {p}%가 다른 적에게도 번진다"),
    /** 멸망의 지팡이 */
    RUIN(3, "멸망", 0.10, "상태이상이 걸린 적에게 주는 피해 +{p}%"),
    /** 기사단 판금 갑옷 */
    OATH(4, "맹세", 0.15, "HP가 절반 이하면 받는 피해 -{p}%"),
    /** 천상의 판금 갑옷 */
    VEIL(5, "빛의 장막", 0.03, "방어 태세를 취하면 최대 HP의 {p}% 회복"),
    /** 악마의 가면 */
    CURSE(6, "저주", 0.20, "공격력 +{p}%, 대신 모든 회복량 -20%"),
    /** 광륜의 투구 */
    HALO(7, "광륜", 3, "철모의 대비가 전투 첫 {n}턴 동안 이어진다");

    /** 가면의 광기가 켜지는 HP 비율 */
    public static final double FRENZY_HP_RATIO = 0.50;
    /** 기사단 갑옷의 맹세가 켜지는 HP 비율 */
    public static final double OATH_HP_RATIO = 0.50;
    /** 악마의 가면이 줄이는 회복량 */
    public static final double CURSE_HEALING_LOSS = 0.20;

    private final short code;
    private final String title;
    private final double value;
    private final String template;

    EquipmentTrait(String title, double value, String template) {
        this(0, title, value, template);
    }

    EquipmentTrait(int code, String title, double value, String template) {
        this.code = (short) code;
        this.title = title;
        this.value = value;
        this.template = template;
    }

    /** @return 장비 테이블의 special_effect 번호, 종류 특성이면 0 */
    public short code() {
        return code;
    }

    /** @return 특색 이름 */
    public String title() {
        return title;
    }

    /** @return 효과 수치 (비율이거나 횟수) */
    public double value() {
        return value;
    }

    /** @return 영웅 장비의 고유 효과면 true */
    public boolean unique() {
        return code != 0;
    }

    /** @return 수치를 넣은 설명 */
    public String description() {
        return template.replace("{p}", String.valueOf(Math.round(value * 100)))
                .replace("{n}", String.valueOf((int) value));
    }

    /**
     * 장비 하나의 특색을 모은다.
     *
     * @param typeTrait 종류 특성 (종류가 없으면 null)
     * @param code      special_effect 번호
     * @return 종류 특성, 고유 효과 순. 모르는 번호는 무시한다
     */
    public static List<EquipmentTrait> listOf(EquipmentTrait typeTrait, short code) {
        List<EquipmentTrait> traits = new ArrayList<>();
        if (typeTrait != null) traits.add(typeTrait);
        for (EquipmentTrait trait : values()) {
            if (trait.unique() && trait.code == code) traits.add(trait);
        }
        return traits;
    }

    /**
     * 특색 목록을 한 줄 글로 만든다 (가이드 답변과 검색 문서용).
     *
     * @param traits 특색
     * @return "이름: 설명"을 이은 문장
     */
    public static String describe(List<EquipmentTrait> traits) {
        return traits.stream().map(t -> t.title + ": " + t.description()).collect(Collectors.joining(". "));
    }
}
