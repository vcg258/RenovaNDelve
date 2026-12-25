package com.renovandelve.game.service;

import com.renovandelve.catalog.mapper.CatalogMapperImpl;
import com.renovandelve.game.domain.GameCharacterEntity;
import com.renovandelve.game.domain.gamestateentity.GameStateEntity;
import com.renovandelve.game.mapper.GameMapperImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;
import com.renovandelve.game.engine.Alignment;
import com.renovandelve.game.engine.FactionForm;

import static org.assertj.core.api.Assertions.assertThat;

/** 상태 응답에 붙는, 엔진이 계산한 값 */
class StatusAssemblerTest {

    private static final int FORM = Alignment.TIER_THRESHOLDS[FactionForm.FORM_TIER - 1];

    private final StatusAssembler assembler = new StatusAssembler(new GameMapperImpl(new CatalogMapperImpl()));

    @Test
    @DisplayName("마계화면 쿨타임 스킬에 치를 HP(최대 HP의 6% 올림)를 내려준다")
    void bloodPriceForFiend() {
        assertThat(assembler.toStatusDTO(game(0, FORM, 0)).getBloodPrice()).isEqualTo(8);
    }

    @Test
    @DisplayName("마계화가 아니면 피의 대가는 없다")
    void noBloodPriceOtherwise() {
        assertThat(assembler.toStatusDTO(game(0, FORM - 1, 0)).getBloodPrice()).isNull();
        assertThat(assembler.toStatusDTO(game(FORM, 0, 0)).getBloodPrice()).isNull();
    }

    // 헬퍼 메서드

    private GameStateEntity game(int heaven, int abyss, int human) {
        GameCharacterEntity character = GameCharacterEntity.builder()
                .currentHp(100).maxHp(125).attack(10).defense(3).build();
        GameStateEntity gameState = GameStateEntity.builder()
                .gameStateId(1L).currentStage(1).currentNodeId(3L)
                .gameCharacter(new ArrayList<>(List.of(character)))
                .build();
        ReflectionTestUtils.setField(gameState, "heavenAffinity", heaven);
        ReflectionTestUtils.setField(gameState, "abyssAffinity", abyss);
        ReflectionTestUtils.setField(gameState, "humanAffinity", human);
        return gameState;
    }
}
