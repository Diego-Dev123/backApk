package com.appdiev.ApiRest.dto.address;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
public class CreateAddressRequest {

    // opcional: el dueño es el usuario del token; si se envía debe coincidir con él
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
}
