package com.appdiev.ApiRest.dto.order;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

// cambio de estado del admin; transportadora y guía son obligatorias para EN_CAMINO
@Data
public class UpdateOrderRequest {
    private String status;

    private String carrier;

    @JsonProperty("tracking_number")
    private String trackingNumber;
}
