package com.renovandelve.game.dto;

import com.renovandelve.catalog.dto.RelicDTO;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class GameRelicInventoryDTO {
    private Long slotId; // 슬릇 고유 ID
    private GameStateDTO gameState; // 게임 세션 ID (FK)
    private RelicDTO relic; // 유물 ID (FK)
}
