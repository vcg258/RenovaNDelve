package com.renovandelve.catalog.mapper;

import com.renovandelve.catalog.domain.EquipmentSet;
import com.renovandelve.catalog.domain.EquipmentTrait;
import com.renovandelve.catalog.domain.MonsterEntity;
import com.renovandelve.catalog.domain.armorentity.ArmorEntity;
import com.renovandelve.catalog.domain.consumableentity.ConsumableEntity;
import com.renovandelve.catalog.domain.helmetentity.HelmetEntity;
import com.renovandelve.catalog.domain.relicentity.RelicEntity;
import com.renovandelve.catalog.domain.skillentity.SkillEntity;
import com.renovandelve.catalog.domain.weaponentity.WeaponEntity;
import com.renovandelve.catalog.dto.ArmorDTO;
import com.renovandelve.catalog.dto.ConsumableDTO;
import com.renovandelve.catalog.dto.EquipmentTraitDTO;
import com.renovandelve.catalog.dto.HelmetDTO;
import com.renovandelve.catalog.dto.MonsterDTO;
import com.renovandelve.catalog.dto.RelicDTO;
import com.renovandelve.catalog.dto.SkillDTO;
import com.renovandelve.catalog.dto.WeaponDTO;
import com.renovandelve.game.dto.SkillInfoDTO;
import com.renovandelve.global.config.MapStructConfig;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.util.List;

/**
 * 게임 데이터(장비·스킬·유물·소모품·몬스터) 엔티티를 DTO로 옮긴다. 필드 이름이 같아 설정 없이 1:1로 옮겨진다.
 */
@Mapper(config = MapStructConfig.class)
public interface CatalogMapper {

    /** 원정 준비에서 아직 얻지 못한 항목의 이름 (도감의 빈칸과 같다) */
    String LOCKED_NAME = "???";

    /**
     * @param trait 장비 특색
     * @return DTO (설명에는 실제 수치가 들어간다)
     */
    @Mapping(target = "description", expression = "java(trait.description())")
    @Mapping(target = "unique", expression = "java(trait.unique())")
    EquipmentTraitDTO toTraitDTO(EquipmentTrait trait);

    /**
     * @param traits 장비 특색 목록
     * @return DTO 목록 (null이면 null)
     */
    List<EquipmentTraitDTO> toTraitDTOs(List<EquipmentTrait> traits);

    /**
     * @param set 장비 세트
     * @return 카드에 적는 세트 설명 (세트가 없으면 null)
     */
    @Named("setNote")
    default String toSetNote(EquipmentSet set) {
        return set == null ? null : set.note();
    }

    /**
     * @param weapon 무기
     * @return DTO (무기가 null이면 null)
     */
    @Mapping(target = "traits", expression = "java(toTraitDTOs(weapon.traits()))")
    @Mapping(target = "setNote", source = "equipmentSet", qualifiedByName = "setNote")
    WeaponDTO toWeaponDTO(WeaponEntity weapon);

    /**
     * @param weapons 무기 목록
     * @return DTO 목록
     */
    List<WeaponDTO> toWeaponDTOs(List<WeaponEntity> weapons);

    /**
     * 원정 준비의 잠긴 무기. 종류와 등급만 남기고 이름·능력치·비용·설명은 보내지 않는다.
     *
     * @param weapon 무기
     * @return 가린 DTO
     */
    @Named("locked") // 일반 변환과 겹치지 않게, 이름을 지정해 부를 때만 쓴다
    @Mapping(target = "name", constant = LOCKED_NAME)
    @Mapping(target = "atkBonus", ignore = true)
    @Mapping(target = "traits", ignore = true)
    @Mapping(target = "setNote", ignore = true)
    @Mapping(target = "scoreCost", ignore = true)
    @Mapping(target = "description", ignore = true)
    WeaponDTO toLockedWeaponDTO(WeaponEntity weapon);

    /**
     * @param armor 갑옷
     * @return DTO (갑옷이 null이면 null)
     */
    @Mapping(target = "traits", expression = "java(toTraitDTOs(armor.traits()))")
    @Mapping(target = "setNote", source = "equipmentSet", qualifiedByName = "setNote")
    ArmorDTO toArmorDTO(ArmorEntity armor);

    /**
     * @param armors 갑옷 목록
     * @return DTO 목록
     */
    List<ArmorDTO> toArmorDTOs(List<ArmorEntity> armors);

    /**
     * 원정 준비의 잠긴 갑옷. 종류와 등급만 남긴다.
     *
     * @param armor 갑옷
     * @return 가린 DTO
     */
    @Named("locked") // 일반 변환과 겹치지 않게, 이름을 지정해 부를 때만 쓴다
    @Mapping(target = "name", constant = LOCKED_NAME)
    @Mapping(target = "defBonus", ignore = true)
    @Mapping(target = "traits", ignore = true)
    @Mapping(target = "setNote", ignore = true)
    @Mapping(target = "scoreCost", ignore = true)
    @Mapping(target = "description", ignore = true)
    ArmorDTO toLockedArmorDTO(ArmorEntity armor);

    /**
     * @param helmet 투구
     * @return DTO (투구가 null이면 null)
     */
    @Mapping(target = "traits", expression = "java(toTraitDTOs(helmet.traits()))")
    @Mapping(target = "setNote", source = "equipmentSet", qualifiedByName = "setNote")
    HelmetDTO toHelmetDTO(HelmetEntity helmet);

    /**
     * @param helmets 투구 목록
     * @return DTO 목록
     */
    List<HelmetDTO> toHelmetDTOs(List<HelmetEntity> helmets);

    /**
     * 원정 준비의 잠긴 투구. 종류와 등급만 남긴다.
     *
     * @param helmet 투구
     * @return 가린 DTO
     */
    @Named("locked") // 일반 변환과 겹치지 않게, 이름을 지정해 부를 때만 쓴다
    @Mapping(target = "name", constant = LOCKED_NAME)
    @Mapping(target = "hpBonus", ignore = true)
    @Mapping(target = "traits", ignore = true)
    @Mapping(target = "setNote", ignore = true)
    @Mapping(target = "scoreCost", ignore = true)
    @Mapping(target = "description", ignore = true)
    HelmetDTO toLockedHelmetDTO(HelmetEntity helmet);

    /**
     * 스킬을 슬롯·도감용 DTO로 옮긴다 (ID 없음).
     *
     * @param skill 스킬
     * @return DTO
     */
    SkillDTO toSkillDTO(SkillEntity skill);

    /**
     * 스킬을 고르는 화면(원정 준비, 보상)용 DTO로 옮긴다 (ID 포함).
     *
     * @param skill 스킬
     * @return DTO
     */
    SkillInfoDTO toSkillInfoDTO(SkillEntity skill);

    /**
     * @param skills 스킬 목록
     * @return 고르는 화면용 DTO 목록
     */
    List<SkillInfoDTO> toSkillInfoDTOs(List<SkillEntity> skills);

    /**
     * 원정 준비의 잠긴 스킬. 종류(대상, 상태이상)와 등급만 남기고 계수·비용·쿨타임·설명은 보내지 않는다.
     *
     * @param skill 스킬
     * @return 가린 DTO
     */
    @Named("locked") // 일반 변환과 겹치지 않게, 이름을 지정해 부를 때만 쓴다
    @Mapping(target = "name", constant = LOCKED_NAME)
    @Mapping(target = "attackCount", ignore = true)
    @Mapping(target = "coefficient", ignore = true)
    @Mapping(target = "cost", ignore = true)
    @Mapping(target = "cooldown", ignore = true)
    @Mapping(target = "effectStack", ignore = true)
    @Mapping(target = "description", ignore = true)
    SkillInfoDTO toLockedSkillInfoDTO(SkillEntity skill);

    /**
     * @param relic 유물
     * @return DTO
     */
    RelicDTO toRelicDTO(RelicEntity relic);

    /**
     * @param relics 유물 목록
     * @return DTO 목록
     */
    List<RelicDTO> toRelicDTOs(List<RelicEntity> relics);

    /**
     * 원정 준비의 잠긴 유물. 등급만 남긴다.
     *
     * @param relic 유물
     * @return 가린 DTO
     */
    @Named("locked") // 일반 변환과 겹치지 않게, 이름을 지정해 부를 때만 쓴다
    @Mapping(target = "name", constant = LOCKED_NAME)
    @Mapping(target = "effectDesc", ignore = true)
    @Mapping(target = "scoreCost", ignore = true)
    RelicDTO toLockedRelicDTO(RelicEntity relic);

    /**
     * @param consumable 소모품
     * @return DTO
     */
    ConsumableDTO toConsumableDTO(ConsumableEntity consumable);

    /**
     * @param consumables 소모품 목록
     * @return DTO 목록
     */
    List<ConsumableDTO> toConsumableDTOs(List<ConsumableEntity> consumables);

    /**
     * @param monster 몬스터
     * @return DTO
     */
    MonsterDTO toMonsterDTO(MonsterEntity monster);

    /**
     * @param monsters 몬스터 목록
     * @return DTO 목록
     */
    List<MonsterDTO> toMonsterDTOs(List<MonsterEntity> monsters);
}
