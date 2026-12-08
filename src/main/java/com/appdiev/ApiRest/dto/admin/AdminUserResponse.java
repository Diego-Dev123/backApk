package com.appdiev.ApiRest.dto.admin;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;
import java.util.List;

public record AdminUserResponse(
        Long id,
        String name,
        String lastname,
        String email,
        String phone,
        String image,
        boolean active,
        List<String> roles,
        @JsonProperty("created_at") LocalDateTime createdAt,
        @JsonProperty("last_login_at") LocalDateTime lastLoginAt
) {
}
