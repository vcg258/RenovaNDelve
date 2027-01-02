package com.renovandelve.catalog.domain;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * 장비 세트. 무기, 갑옷, 투구 중 같은 세트를 2개 갖추면 첫 효과가, 3개 갖추면 둘째 효과까지 켜진다.
 * 어떤 장비가 어떤 세트인지는 장비 테이블의 {@code equipment_set}이 정한다.
 *
 * 수치는 여기 한곳에만 둔다. 설명 속 {@code {p}}는 수치의 백분율, {@code {n}}은 수치 그대로다.
 */
@Getter
@RequiredArgsConstructor
public enum EquipmentSet {
    HEAVENLY("천상 기사단", 0.08, "받는 피해 -{p}%", 0.06, "전투에서 이기면 최대 HP의 {p}% 회복"),
    ABYSSAL("마계 군주", 0.08, "공격력 +{p}%", 0.10, "치명타 확률 +{p}%"),
    RAMPART("성벽 수비대", 3, "방어력 +{n}", 0.25, "방어 태세로 받는 피해 추가 -{p}%"),
    PILGRIM("순례자", 0.05, "전투에서 이기면 최대 HP의 {p}% 회복", 0.20, "전투로 얻는 골드와 경험치 +{p}%"),
    ARCANE("궁정 마법사", 0.08, "스킬 피해 +{p}%", 1, "출혈, 화상, 독을 걸 때 {n}스택 추가"),
    SHADOW("그림자 도적단", 0.08, "치명타 확률 +{p}%", 0.10, "회피 확률 +{p}%");

    /** 첫 효과가 켜지는 개수 */
    public static final int FIRST_PIECES = 2;
    /** 둘째 효과가 켜지는 개수 */
    public static final int FULL_PIECES = 3;

    private final String title;
    private final double firstValue;
    private final String firstTemplate;
    private final double fullValue;
    private final String fullTemplate;

    /** @return 카드에 적는 한 줄: "이름 세트 — 2개 효과, 3개 효과" */
    public String note() {
        return "%s 세트 — %d개 %s, %d개 %s".formatted(title, FIRST_PIECES, fill(firstTemplate, firstValue),
                FULL_PIECES, fill(fullTemplate, fullValue));
    }

    /**
     * 착용한 장비로 켜진 세트 효과.
     *
     * @param worn 착용한 장비들의 세트 (세트가 없는 장비는 null)
     * @return 효과마다 한 줄: "이름 2세트 — 효과"
     */
    public static List<String> activeOf(Collection<EquipmentSet> worn) {
        List<String> active = new ArrayList<>();
        for (EquipmentSet set : values()) {
            int pieces = Collections.frequency(worn, set);
            if (pieces >= FIRST_PIECES) {
                active.add("%s %d세트 — %s".formatted(set.title, FIRST_PIECES, fill(set.firstTemplate, set.firstValue)));
            }
            if (pieces >= FULL_PIECES) {
                active.add("%s %d세트 — %s".formatted(set.title, FULL_PIECES, fill(set.fullTemplate, set.fullValue)));
            }
        }
        return active;
    }

    /** 설명의 자리표시에 수치를 넣는다 */
    private static String fill(String template, double value) {
        return template.replace("{p}", String.valueOf(Math.round(value * 100)))
                .replace("{n}", String.valueOf((int) value));
    }
}
