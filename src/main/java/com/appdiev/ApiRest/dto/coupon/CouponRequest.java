package com.appdiev.ApiRest.dto.coupon;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class CouponRequest {
    private String code;
    private String description;
    // PERCENT o FIXED
    private String type;
    private BigDecimal value;
    @JsonProperty("max_discount")
    private BigDecimal maxDiscount;
    @JsonProperty("min_purchase")
    private BigDecimal minPurchase;
    @JsonProperty("max_uses")
    private Integer maxUses;
    @JsonProperty("max_uses_per_user")
    private Integer maxUsesPerUser;
    @JsonProperty("starts_at")
    private LocalDateTime startsAt;
    @JsonProperty("expires_at")
    private LocalDateTime expiresAt;
    private Boolean active;
    @JsonProperty("product_ids")
    private List<Long> productIds;
    @JsonProperty("category_ids")
    private List<Long> categoryIds;
}
