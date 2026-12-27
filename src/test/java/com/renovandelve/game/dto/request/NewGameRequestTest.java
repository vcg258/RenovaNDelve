package com.renovandelve.game.dto.request;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 새 게임 요청 검증: 화면을 거치지 않고 만든 요청도 서버 오류가 아니라 잘못된 요청으로 답해야 한다.
 */
class NewGameRequestTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    @DisplayName("스킬이나 유물 목록에 빈 값이 있으면 거부한다")
    void rejectsNullItems() {
        assertThat(validator.validate(request(Collections.singletonList(null), List.of()))).hasSize(1);
        assertThat(validator.validate(request(List.of(), Collections.singletonList(null)))).hasSize(1);
    }

    @Test
    @DisplayName("목록이 없거나 값이 모두 있으면 통과한다")
    void acceptsNormalRequest() {
        assertThat(validator.validate(request(null, null))).isEmpty();
        assertThat(validator.validate(request(List.of(1L), List.of(2L)))).isEmpty();
    }

    // 헬퍼 메서드

    private NewGameRequest request(List<Long> skillIds, List<Long> relicIds) {
        return new NewGameRequest("EASY", null, null, null, skillIds, null, relicIds, null);
    }
}
