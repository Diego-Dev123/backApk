package com.appdiev.ApiRest.dto.geo;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Lugar devuelto a la app. No depende del proveedor: si mañana se cambia Geoapify por otro servicio,
 * la app sigue recibiendo el mismo formato.
 *
 * @param label           texto principal para listas ("Carrera 25 # 15-26" o el nombre del lugar)
 * @param detail          texto secundario ("La Aurora, Pasto, Nariño")
 * @param address         dirección con nomenclatura colombiana, o null si el resultado no tiene vía
 * @param name            nombre del lugar cuando es un establecimiento o punto de interés
 * @param houseNumber     placa normalizada ("15-26"), o null
 * @param municipality    municipio más probable, ya sin prefijos como "Perímetro Urbano"
 * @param localityNames   nombres candidatos para reconocer el municipio en DIVIPOLA, en orden de prioridad
 * @param precision       building (placa), street (vía) o area (barrio, municipio...)
 * @param distanceMeters  en la geocodificación inversa, distancia entre el punto pedido y el resultado
 */
public record GeoPlaceResponse(
        String label,
        String detail,
        String address,
        String name,
        String street,
        @JsonProperty("house_number") String houseNumber,
        String neighborhood,
        String municipality,
        @JsonProperty("locality_names") List<String> localityNames,
        String department,
        @JsonProperty("country_code") String countryCode,
        double latitude,
        double longitude,
        String precision,
        Double confidence,
        @JsonProperty("distance_m") Double distanceMeters
) {
}
