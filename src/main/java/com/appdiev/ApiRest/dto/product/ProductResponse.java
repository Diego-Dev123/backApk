package com.appdiev.ApiRest.dto.product;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;

@Data
public class ProductResponse {

    private Long id;
    @JsonProperty("id_category")
    private Long idCategory;
    private String name;
    private String description;
    private BigDecimal price;

    // inventario visible para el cliente: disponible (null = sin control) y estado
    private Integer available;

    @JsonProperty("stock_status")
    private String stockStatus;

    @JsonProperty("tax_rate")
    private BigDecimal taxRate;

    // solo útil para el admin
    @JsonProperty("cost_price")
    private BigDecimal costPrice;

    private Integer stock;

    @JsonProperty("low_stock_threshold")
    private Integer lowStockThreshold;
    // PROXIMAMENTE, PREVENTA o DISPONIBLE
    private String phase;
    @JsonProperty("launch_at")
    private LocalDateTime launchAt;
    @JsonProperty("presale_start_at")
    private LocalDateTime presaleStartAt;
    @JsonProperty("presale_end_at")
    private LocalDateTime presaleEndAt;
    @JsonProperty("presale_price")
    private BigDecimal presalePrice;
    @JsonProperty("presale_limit")
    private Integer presaleLimit;
    @JsonProperty("presale_left")
    private Integer presaleLeft;
    @JsonProperty("presale_ships_at")
    private java.time.LocalDate presaleShipsAt;
    // precio que paga el cliente hoy: precio sin IVA (preventa o normal) + IVA
    @JsonProperty("effective_price")
    private BigDecimal effectivePrice;
    // el mismo precio de hoy sin IVA y el IVA que se le suma
    @JsonProperty("base_price")
    private BigDecimal basePrice;
    @JsonProperty("tax_amount")
    private BigDecimal taxAmount;
    // tarifa aplicada (la del producto o la general)
    @JsonProperty("applied_tax_rate")
    private BigDecimal appliedTaxRate;
    // precio normal (sin preventa) con IVA, para mostrar "antes" en preventas
    @JsonProperty("price_with_tax")
    private BigDecimal priceWithTax;
    private String image1;
    private String image2;

    @JsonProperty("created_at")
    private LocalDateTime createdAt;
    @JsonProperty("updated_at")
    private LocalDateTime updatedAt;

    @JsonProperty("deleted_at")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private OffsetDateTime deletedAt;

}
