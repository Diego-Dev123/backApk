package com.appdiev.ApiRest.dto.geo.geoapify;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/** Respuesta de la API de geocodificación de Geoapify con format=json (solo los campos que se usan). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GeoapifyResponse(List<Result> results) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Result(
            String name,
            String street,
            String housenumber,
            String neighbourhood,
            String suburb,
            String district,
            String city,
            String county,
            String state,
            @JsonProperty("country_code") String countryCode,
            Double lat,
            Double lon,
            @JsonProperty("result_type") String resultType,
            @JsonProperty("address_line1") String addressLine1,
            @JsonProperty("address_line2") String addressLine2,
            Double distance,
            Rank rank
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Rank(
            Double confidence,
            @JsonProperty("match_type") String matchType
    ) {
    }
}
