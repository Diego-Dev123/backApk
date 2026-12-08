package com.appdiev.ApiRest.dto.inventory;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;

public record MovementResponse(
        Long id,
        String type,
        int quantity,
        @JsonProperty("stock_after") Integer stockAfter,
        @JsonProperty("reserved_after") Integer reservedAfter,
        String reason,
        @JsonProperty("id_order") Long orderId,
        @JsonProperty("created_at") LocalDateTime createdAt
) {
}
