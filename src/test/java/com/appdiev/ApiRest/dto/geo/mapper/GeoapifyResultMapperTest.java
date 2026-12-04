package com.appdiev.ApiRest.dto.geo.mapper;

import com.appdiev.ApiRest.dto.geo.GeoPlaceResponse;
import com.appdiev.ApiRest.dto.geo.geoapify.GeoapifyResponse.Rank;
import com.appdiev.ApiRest.dto.geo.geoapify.GeoapifyResponse.Result;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GeoapifyResultMapperTest {

    private static Result result(String name, String street, String house, String suburb, String city, String county,
                                 String state, String country, double lat, double lon, String type, Double distance) {
        return new Result(name, street, house, null, suburb, null, city, county, state, country, lat, lon, type,
                null, null, distance, new Rank(1.0, "full_match"));
    }

    @Test
    void reverseInPastoUsesColombianFormatAndOfficialDepartmentName() {
        Result r = result(null, "Kr 25", "15 26", null, null, "Pasto", "Narino", "co",
                1.213667, -77.281029, "building", 10.8);
        GeoPlaceResponse p = GeoapifyResultMapper.toPlace(r, true).orElseThrow();
        assertEquals("Carrera 25 # 15-26", p.address());
        assertEquals("building", p.precision());
        assertEquals("Pasto", p.municipality());
        assertEquals("Nariño", p.department());
        assertEquals("Carrera 25 # 15-26", p.label());
    }

    @Test
    void reverseDropsHouseNumberThatIsFarFromThePoint() {
        Result r = result(null, "Cl 6", "5 80", "Nuevo horizonte", "Yumbo", "Yumbo", "Valle del Cauca", "co",
                3.582294, -76.49512, "building", 75.0);
        GeoPlaceResponse p = GeoapifyResultMapper.toPlace(r, true).orElseThrow();
        assertEquals("Calle 6", p.address());
        assertNull(p.houseNumber());
        assertEquals("street", p.precision());
        assertEquals("Nuevo horizonte", p.neighborhood());
    }

    @Test
    void cleansCityNamesAndIgnoresRegionalCounties() {
        Result cali = result("Avenida Calle 5", "Avenida Calle 5", null, "Comuna 19", "Cali ciudad", "Sur",
                "Valle del Cauca", "co", 3.4368, -76.5392, "street", null);
        GeoPlaceResponse p = GeoapifyResultMapper.toPlace(cali, false).orElseThrow();
        assertEquals("Cali", p.municipality());
        assertEquals(List.of("Cali", "Cali ciudad"), p.localityNames());
        assertTrue(GeoapifyResultMapper.matchesMunicipality(p, "Santiago de Cali"));
        assertFalse(GeoapifyResultMapper.matchesMunicipality(p, "Yumbo"));

        Result pasto = result("Calle 18", "Calle 18", null, null, "Perímetro Urbano Pasto", "Pasto", "Nariño", "co",
                1.2287, -77.2889, "street", null);
        assertEquals("Pasto", GeoapifyResultMapper.toPlace(pasto, false).orElseThrow().municipality());

        Result ipiales = result("Calle 13", "Calle 13", null, null, "Ipiales", "Exprovincia de Obando", "Nariño", "co",
                0.8255, -77.6386, "street", null);
        assertEquals(List.of("Ipiales"), GeoapifyResultMapper.toPlace(ipiales, false).orElseThrow().localityNames());
    }

    @Test
    void bogotaGetsItsDistrictEvenWhenTheStateIsARegion() {
        Result r = result(null, "Cl 13", "18A 40", null, "Bogotá", "Bogotá, D.C.", "Distrito Especial", "co",
                4.60943, -74.081948, "building", 40.7);
        GeoPlaceResponse p = GeoapifyResultMapper.toPlace(r, true).orElseThrow();
        assertEquals("Bogotá, D.C.", p.department());
        // la placa más cercana está a 40,7 m (umbral 40 m): se conserva la vía, no un número que no es del punto
        assertEquals("Calle 13", p.address());
        assertEquals("street", p.precision());
    }

    @Test
    void pointsOfInterestKeepTheirNameAndStreet() {
        Result r = result("Jugos La Jarra", "Carrera 4", "2-13", "Nuevo horizonte", "Yumbo", "Sur", "Valle del Cauca",
                "co", 3.583721, -76.4946478, "amenity", null);
        GeoPlaceResponse p = GeoapifyResultMapper.toPlace(r, false).orElseThrow();
        assertEquals("Jugos La Jarra", p.label());
        assertEquals("Jugos La Jarra", p.name());
        assertEquals("Carrera 4 # 2-13", p.address());
        assertEquals("Carrera 4 # 2-13, Nuevo horizonte, Yumbo, Valle del Cauca", p.detail());
    }

    @Test
    void rejectsResultsOutsideColombia() {
        Result quito = result(null, "Av. Amazonas", null, null, "Quito", null, "Pichincha", "ec",
                -0.18, -78.48, "street", null);
        assertTrue(GeoapifyResultMapper.toPlace(quito, false).isEmpty());
        Result wrongCoords = result(null, "Calle 1", null, null, "Pasto", null, "Nariño", "co",
                40.4, -3.7, "street", null);
        assertTrue(GeoapifyResultMapper.toPlace(wrongCoords, false).isEmpty());
    }
}
