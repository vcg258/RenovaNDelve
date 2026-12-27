package com.renovandelve.game.dto.request;

import java.util.List;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 새 게임 생성 요청.
 * 장비/스킬/유물은 ID로만 받고, 실제 검증(존재 여부, 스타팅 포인트 예산)은 서버가 수행한다.
 */
public record NewGameRequest(
        String difficulty,      // EASY / NORMAL / HARD / HELL
        Long weaponId,          // null이면 기본 무기(scoreCost 0)
        Long armorId,           // null이면 기본 갑옷
        Long helmetId,          // null이면 기본 투구
        @Size(max = 10, message = "선택한 스킬이 너무 많습니다.")
        List<@NotNull(message = "스킬 ID가 비어 있습니다.") Long> skillIds,    // 비어있으면 기본 공격만
        @Size(max = 10, message = "선택한 서약이 너무 많습니다.")
        List<String> pacts,     // 서약 코드 목록 (선택 사항)

        @Size(max = 20, message = "선택한 유물이 너무 많습니다.")
        List<@NotNull(message = "유물 ID가 비어 있습니다.") Long> relicIds,    // 선택 사항

        String origin           // 출신 코드 (없으면 방랑자, 잠긴 출신은 거부)
) {
}
