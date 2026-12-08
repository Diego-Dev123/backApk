package com.appdiev.ApiRest.dto.inventory;

import com.fasterxml.jackson.annotation.JsonProperty;

public record InventoryItemResponse(
        Long id,
        String name,
        String image,
        Integer stock,
        Integer reserved,
        Integer available,
        Integer sold,
        @JsonProperty("low_stock_threshold") Integer lowStockThreshold,
        @JsonProperty("stock_status") String stockStatus,
        boolean low
) {
}
