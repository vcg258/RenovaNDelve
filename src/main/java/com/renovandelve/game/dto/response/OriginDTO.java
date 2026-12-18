package com.renovandelve.game.dto.response;

/**
 * 원정 준비의 출신 한 칸.
 */
public record OriginDTO(
        String code,       // 출신 코드
        String label,      // 이름
        String effect,     // 시작할 때 바뀌는 것
        String condition,  // 여는 조건 (방랑자는 null)
        String faction,    // 안고 시작하는 성향의 세력 (HEAVEN / ABYSS / HUMAN, 없으면 null). 화면 색에 쓴다
        int budgetBonus,   // 원정 준비 예산 추가분 (화면의 남은 포인트 계산용)
        boolean unlocked   // 고를 수 있는지
) {
}
