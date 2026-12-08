package com.appdiev.ApiRest.dto.order;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;

import com.appdiev.ApiRest.dto.product.ProductResponse;
import lombok.Data;

@Data
public class OrderProductResponse {

    private ProductResponse product;

    private Long quantity;

    // precio unitario pagado
    private BigDecimal price;

    @JsonProperty("tax_rate")
    private BigDecimal taxRate;

    private BigDecimal discount;
}
