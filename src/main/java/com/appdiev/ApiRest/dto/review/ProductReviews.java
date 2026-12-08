package com.appdiev.ApiRest.dto.review;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

// resumen de calificaciones + reseñas; can_review dice si el usuario puede calificar ya
public record ProductReviews(
        double average,
        long count,
        List<Long> distribution,
        @JsonProperty("can_review") boolean canReview,
        @JsonProperty("review_order_id") Long reviewOrderId,
        List<ReviewResponse> reviews
) {
}
