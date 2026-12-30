package com.renovandelve.catalog.domain.armorentity;

import com.renovandelve.collection.domain.CollectionArmorEntity;
import com.renovandelve.game.domain.GameEquipmentEntity;
import com.renovandelve.catalog.domain.EquipmentSet;
import com.renovandelve.catalog.domain.EquipmentTrait;
import com.renovandelve.catalog.domain.Rarity;
import jakarta.persistence.*;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.*;

import java.util.List;

@Getter
@Entity
@Builder
@ToString
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Table(name = "armor")
public class ArmorEntity {
    @PositiveOrZero
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id private Long armorId; // 갑옷 고유 ID

    @Column(length = 50, nullable = false)
    private String name; // 갑옷 명

    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private Type type; // 가죽 / 천 / 체인 / 판금

    @Builder.Default // 디폴트를 걸어줌으로써 필드에 선언해준 기본값 0은 빌더에서 값을 제외하더라도 0으로 들어옴
    @Column(nullable = false)
    private int defBonus = 0; // 추가 방어력 (단검 -, 둔기 +)

    @PositiveOrZero
    private short specialEffect; // 고유 효과 번호 (EquipmentTrait.code, 없으면 0)

    @PositiveOrZero
    @Builder.Default
    @Column(nullable = false)
    private int scoreCost = 0; // 스타팅 포인트 비용

//    @Column(length = 10, nullable = false)

    // TEXT 타입 대체자
    @Column(length = Integer.MAX_VALUE)
    private String description; // 갑옷 설명

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private Rarity rarity = Rarity.COMMON; // 등급 (COMMON / RARE / EPIC). 상점·전리품의 등장 확률을 정한다 (V8)

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private EquipmentSet equipmentSet; // 세트 (없으면 null, V12)

    /* FK (부모) */
    @ToString.Exclude
    @OneToMany(mappedBy = "armor")
    private List<GameEquipmentEntity> gameEquipment;

    @ToString.Exclude
    @OneToMany(mappedBy = "armor")
    private List<CollectionArmorEntity> collectionArmor;

    /**
     * 이 갑옷의 특색. 종류마다 특성이 하나 있고, 영웅 장비는 고유 효과(special_effect)가 더 붙는다.
     *
     * @return 특색 목록 (종류 특성, 고유 효과 순)
     */
    public List<EquipmentTrait> traits() {
        EquipmentTrait typeTrait = type == null ? null : switch (type) {
            case CLOTH -> EquipmentTrait.FOCUS;
            case LEATHER -> EquipmentTrait.EVASION;
            case CHAIN -> EquipmentTrait.SPREAD;
            case METAL -> EquipmentTrait.CUSHION;
        };
        return EquipmentTrait.listOf(typeTrait, specialEffect);
    }
}
