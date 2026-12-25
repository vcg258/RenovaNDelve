package com.renovandelve.ai.tools;

import com.renovandelve.catalog.domain.EquipmentTrait;
import com.renovandelve.catalog.domain.armorentity.ArmorEntity;
import com.renovandelve.catalog.domain.helmetentity.HelmetEntity;
import com.renovandelve.catalog.domain.weaponentity.WeaponEntity;
import com.renovandelve.catalog.repository.ArmorRepository;
import com.renovandelve.catalog.repository.ConsumableRepository;
import com.renovandelve.catalog.repository.HelmetRepository;
import com.renovandelve.catalog.repository.RelicRepository;
import com.renovandelve.catalog.repository.WeaponRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 가이드의 장비 사전 조회: 이름으로 묻든 목록으로 묻든 특성이 함께 나와야 한다.
 */
@ExtendWith(MockitoExtension.class)
class GameToolsTest {

    @Mock private HelmetRepository helmetRepository;
    @Mock private ArmorRepository armorRepository;
    @Mock private WeaponRepository weaponRepository;
    @Mock private ConsumableRepository consumableRepository;
    @Mock private RelicRepository relicRepository;
    @InjectMocks private GameTools tools;

    @Test
    @DisplayName("투구: 종류 특성과 영웅 장비의 고유 효과를 모두 알려 준다")
    void helmetTraits() {
        HelmetEntity helmet = mock(HelmetEntity.class);
        when(helmet.getName()).thenReturn("광륜의 투구");
        when(helmet.traits()).thenReturn(List.of(EquipmentTrait.BRACE, EquipmentTrait.HALO));
        when(helmetRepository.findByNameContains("광륜의 투구")).thenReturn(Optional.of(helmet));
        when(helmetRepository.findAll()).thenReturn(List.of(helmet));

        assertThat(tools.getHelmetDescription("광륜의 투구"))
                .contains("특성 : " + line(EquipmentTrait.BRACE) + ". " + line(EquipmentTrait.HALO));
        assertThat(tools.getAllHelmets()).contains(line(EquipmentTrait.BRACE), line(EquipmentTrait.HALO));
    }

    @Test
    @DisplayName("갑옷: 특성을 알려 준다")
    void armorTraits() {
        ArmorEntity armor = mock(ArmorEntity.class);
        when(armor.getName()).thenReturn("가죽 갑옷");
        when(armor.traits()).thenReturn(List.of(EquipmentTrait.EVASION));
        when(armorRepository.findByNameContains("가죽 갑옷")).thenReturn(Optional.of(armor));
        when(armorRepository.findAll()).thenReturn(List.of(armor));

        assertThat(tools.getArmorDescription("가죽 갑옷")).contains("특성 : " + line(EquipmentTrait.EVASION));
        assertThat(tools.getAllArmors()).contains(line(EquipmentTrait.EVASION));
    }

    @Test
    @DisplayName("무기: 특성을 알려 준다")
    void weaponTraits() {
        WeaponEntity weapon = mock(WeaponEntity.class);
        when(weapon.getName()).thenReturn("장검");
        when(weapon.traits()).thenReturn(List.of(EquipmentTrait.FLOW));
        when(weaponRepository.findByNameContains("장검")).thenReturn(Optional.of(weapon));
        when(weaponRepository.findAll()).thenReturn(List.of(weapon));

        assertThat(tools.getWeaponDescription("장검")).contains("특성 : " + line(EquipmentTrait.FLOW));
        assertThat(tools.getAllWeapons()).contains(line(EquipmentTrait.FLOW));
    }

    // 헬퍼 메서드

    private static String line(EquipmentTrait trait) {
        return trait.getTitle() + ": " + trait.description();
    }
}
