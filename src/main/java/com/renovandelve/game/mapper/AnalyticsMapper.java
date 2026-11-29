package com.renovandelve.game.mapper;

import com.renovandelve.catalog.domain.armorentity.ArmorEntity;
import com.renovandelve.catalog.domain.helmetentity.HelmetEntity;
import com.renovandelve.catalog.domain.relicentity.RelicEntity;
import com.renovandelve.catalog.domain.skillentity.SkillEntity;
import com.renovandelve.catalog.domain.weaponentity.WeaponEntity;
import com.renovandelve.game.dto.response.analytics.AnomalyDTO;
import com.renovandelve.game.dto.response.analytics.ItemPickDTO;
import com.renovandelve.global.config.MapStructConfig;
import com.renovandelve.member.domain.MemberEntity;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.time.LocalDateTime;

/**
 * 운영 콘솔 통계에서 엔티티 값이 들어가는 행을 DTO로 옮긴다.
 * 횟수·비율은 서비스가 계산해 넘기고, 이름·등급·회원 정보는 엔티티에서 읽는다.
 */
@Mapper(config = MapStructConfig.class)
public interface AnalyticsMapper {

    /**
     * @param weapon    무기
     * @param picks     이 무기로 끝난 원정 수
     * @param pickRate  선택률 (%)
     * @param clearRate 클리어율 (%)
     * @return 선택률 행
     */
    @Mapping(target = "id", source = "weapon.weaponId")
    @Mapping(target = "name", source = "weapon.name")
    @Mapping(target = "rarity", source = "weapon.rarity")
    ItemPickDTO toItemPickDTO(WeaponEntity weapon, long picks, double pickRate, double clearRate);

    /**
     * @param armor     갑옷
     * @param picks     이 갑옷으로 끝난 원정 수
     * @param pickRate  선택률 (%)
     * @param clearRate 클리어율 (%)
     * @return 선택률 행
     */
    @Mapping(target = "id", source = "armor.armorId")
    @Mapping(target = "name", source = "armor.name")
    @Mapping(target = "rarity", source = "armor.rarity")
    ItemPickDTO toItemPickDTO(ArmorEntity armor, long picks, double pickRate, double clearRate);

    /**
     * @param helmet    투구
     * @param picks     이 투구로 끝난 원정 수
     * @param pickRate  선택률 (%)
     * @param clearRate 클리어율 (%)
     * @return 선택률 행
     */
    @Mapping(target = "id", source = "helmet.helmetId")
    @Mapping(target = "name", source = "helmet.name")
    @Mapping(target = "rarity", source = "helmet.rarity")
    ItemPickDTO toItemPickDTO(HelmetEntity helmet, long picks, double pickRate, double clearRate);

    /**
     * @param skill     스킬
     * @param picks     이 스킬을 가진 채 끝난 원정 수
     * @param pickRate  선택률 (%)
     * @param clearRate 클리어율 (%)
     * @return 선택률 행
     */
    @Mapping(target = "id", source = "skill.skillId")
    @Mapping(target = "name", source = "skill.name")
    @Mapping(target = "rarity", source = "skill.rarity")
    ItemPickDTO toItemPickDTO(SkillEntity skill, long picks, double pickRate, double clearRate);

    /**
     * @param relic     유물
     * @param picks     이 유물을 가진 채 끝난 원정 수
     * @param pickRate  선택률 (%)
     * @param clearRate 클리어율 (%)
     * @return 선택률 행
     */
    @Mapping(target = "id", source = "relic.relicId")
    @Mapping(target = "name", source = "relic.name")
    @Mapping(target = "rarity", source = "relic.rarity")
    ItemPickDTO toItemPickDTO(RelicEntity relic, long picks, double pickRate, double clearRate);

    /**
     * 걸린 행동 한 건. 회원 행이 없으면(탈퇴 정리 등) 이름과 아이디를 비운다.
     *
     * @param rule     규칙
     * @param memberId 회원 ID
     * @param detail   무엇이 이상한지 한 줄
     * @param at       관련 시각
     * @param member   회원, 없으면 null
     * @return 행
     */
    @Mapping(target = "memberId", source = "memberId")
    @Mapping(target = "nickname", expression = "java(member == null ? null : member.displayName())")
    @Mapping(target = "loginId", source = "member.loginId")
    AnomalyDTO toAnomalyDTO(String rule, Long memberId, String detail, LocalDateTime at, MemberEntity member);
}
