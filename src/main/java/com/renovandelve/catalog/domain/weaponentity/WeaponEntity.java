package com.renovandelve.catalog.domain.weaponentity;

import com.renovandelve.collection.domain.CollectionWeaponEntity;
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
@Table(name = "weapon")
public class WeaponEntity {
    @PositiveOrZero
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id private Long weaponId; // 무기 고유 ID (PK)

    @Column(length = 50, nullable = false)
    private String name; // 무기명

    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private Type type; // 검 / 단검 / 둔기 / 스태프

    @Builder.Default
    @Column(nullable = false)
    private int atkBonus = 0; // 추가 공격력 (단검 : 데미지 - , 둔기 : 데미지 +)

    @PositiveOrZero
    private short specialEffect; // 고유 효과 번호 (EquipmentTrait.code, 없으면 0)

    @PositiveOrZero
    @Builder.Default
    @Column(nullable = false)
    private int scoreCost = 0; // 스타딩 포인트 비용

    // TEXT 타입 대체자
    @Column(length = Integer.MAX_VALUE)
    private String description; // 무기 설명

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private Rarity rarity = Rarity.COMMON; // 등급 (COMMON / RARE / EPIC). 상점·전리품의 등장 확률을 정한다 (V8)

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private EquipmentSet equipmentSet; // 세트 (없으면 null, V12)

    /* FK */
    @ToString.Exclude
    @OneToMany(mappedBy = "weapon")
    private List<GameEquipmentEntity> gameEquipment;

    @ToString.Exclude
    @OneToMany(mappedBy = "weapon")
    private List<CollectionWeaponEntity> collectionWeapon;

    /**
     * 이 무기의 특색. 종류마다 특성이 하나 있고, 영웅 장비는 고유 효과(special_effect)가 더 붙는다.
     *
     * @return 특색 목록 (종류 특성, 고유 효과 순)
     */
    public List<EquipmentTrait> traits() {
        EquipmentTrait typeTrait = type == null ? null : switch (type) {
            case SWORD -> EquipmentTrait.FLOW;
            case DAGGER -> EquipmentTrait.VITAL;
            case BLUNT -> EquipmentTrait.CRUSH;
            case STAFF -> EquipmentTrait.AMPLIFY;
        };
        return EquipmentTrait.listOf(typeTrait, specialEffect);
    }
}
