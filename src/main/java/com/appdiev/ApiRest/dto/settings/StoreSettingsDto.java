package com.appdiev.ApiRest.dto.settings;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;

public record StoreSettingsDto(
        @JsonProperty("general_tax_rate") BigDecimal generalTaxRate,
        @JsonProperty("reservation_minutes") Integer reservationMinutes
) {
}
