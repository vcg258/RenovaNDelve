package com.renovandelve.game.dto;

import com.renovandelve.catalog.dto.ConsumableDTO;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class GameConsumableInventoryDTO {
    private Long slotId; // 슬롯 고유 ID
    private GameStateDTO gameState; // 게임 세션 ID (FK)
    private ConsumableDTO consumable; // 소모품 ID (FK)
}
