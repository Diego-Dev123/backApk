package com.appdiev.ApiRest.dto.review;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
public class ReviewRequest {
    @JsonProperty("id_product")
    private Long productId;
    private Integer rating;
    private String comment;
}
