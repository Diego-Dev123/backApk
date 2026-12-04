package com.appdiev.ApiRest.dto.address;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class AddressResponse {

    private Long id;
    @JsonProperty("id_user")
    private Long idUser;
    private String address;
    private String neighborhood;

    @JsonProperty("department_code")
    private String departmentCode;
    private String department;

    @JsonProperty("municipality_code")
    private String municipalityCode;
    private String municipality;

    private Double latitude;
    private Double longitude;

    @JsonProperty("created_at")
    private LocalDateTime createdAt;
    @JsonProperty("updated_at")
    private LocalDateTime updatedAt;
}
