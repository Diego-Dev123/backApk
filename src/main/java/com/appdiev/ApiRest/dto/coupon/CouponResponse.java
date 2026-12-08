package com.appdiev.ApiRest.dto.coupon;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record CouponResponse(
        Long id,
        String code,
        String description,
        String type,
        BigDecimal value,
        @JsonProperty("max_discount") BigDecimal maxDiscount,
        @JsonProperty("min_purchase") BigDecimal minPurchase,
        @JsonProperty("max_uses") Integer maxUses,
        @JsonProperty("max_uses_per_user") Integer maxUsesPerUser,
        @JsonProperty("starts_at") LocalDateTime startsAt,
        @JsonProperty("expires_at") LocalDateTime expiresAt,
        boolean active,
        long uses,
        @JsonProperty("product_ids") List<Long> productIds,
        @JsonProperty("category_ids") List<Long> categoryIds
) {
}
