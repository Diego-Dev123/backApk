package com.appdiev.ApiRest.dto.inventory;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
public class AdjustStockRequest {
    // ENTRADA o AJUSTE
    private String type;
    private Integer quantity;
    private String reason;
    @JsonProperty("low_stock_threshold")
    private Integer lowStockThreshold;
}
