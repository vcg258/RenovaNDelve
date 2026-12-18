package com.renovandelve.game.dto.response;

/**
 * 메인 화면 배경용: 마지막으로 끝난 원정에서 기운 세력.
 */
public record LastRunDTO(
        String faction // HEAVEN / ABYSS / HUMAN, 끝난 원정이 없거나 기울지 않았으면 null
) {
}
