package com.appdiev.ApiRest.dto.review;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;

public record ReviewResponse(
        Long id,
        @JsonProperty("id_product") Long productId,
        @JsonProperty("product_name") String productName,
        @JsonProperty("user_name") String userName,
        int rating,
        String comment,
        @JsonProperty("comment_hidden") boolean commentHidden,
        @JsonProperty("admin_reply") String adminReply,
        @JsonProperty("created_at") LocalDateTime createdAt,
        boolean mine
) {
}
