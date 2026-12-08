package com.appdiev.ApiRest.dto.order;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.util.List;

// resumen del carrito calculado por el backend (lo que se va a cobrar)
public record QuoteResponse(
        List<Line> lines,
        BigDecimal subtotal,
        @JsonProperty("tax_total") BigDecimal taxTotal,
        @JsonProperty("discount_total") BigDecimal discountTotal,
        BigDecimal total,
        @JsonProperty("coupon_code") String couponCode,
        @JsonProperty("coupon_error") String couponError
) {
    public record Line(
            @JsonProperty("id_product") Long productId,
            String name,
            long quantity,
            @JsonProperty("unit_price") BigDecimal unitPrice,
            @JsonProperty("tax_rate") BigDecimal taxRate,
            BigDecimal discount,
            BigDecimal total,
            Integer available
    ) {
    }
}
