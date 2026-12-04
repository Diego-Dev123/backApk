package com.appdiev.ApiRest.utils;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ColombianAddressFormatterTest {

    // formatos reales devueltos por Geoapify en Pasto, Bogotá, Cali, Ipiales, Pupiales y Yumbo
    @Test
    void expandsAbbreviationsAndFormatsHouseNumbers() {
        assertEquals("Carrera 25 # 15-26", ColombianAddressFormatter.format("Kr 25", "15 26"));
        assertEquals("Calle 13 # 18A-40", ColombianAddressFormatter.format("Cl 13", "18A 40"));
        assertEquals("Calle 18A # 20-128", ColombianAddressFormatter.format("Cl 18a", "20 128"));
        assertEquals("Transversal 3 # 18-17", ColombianAddressFormatter.format("Tv 3", "18 17"));
        assertEquals("Carrera 4 # 5-72", ColombianAddressFormatter.format("Kr 4", "5 72"));
        assertEquals("Calle 6 # 5-80", ColombianAddressFormatter.format("Cl 6", "5 80"));
    }

    @Test
    void keepsFullNamesAndSuffixes() {
        assertEquals("Transversal 60 # 59-24 Sur", ColombianAddressFormatter.format("Transversal 60", "59 24 sur"));
        assertEquals("Transversal 2A # 1C-140", ColombianAddressFormatter.format("Transversal 2A", "1 c 140"));
        assertEquals("Carrera 4 # 5-27", ColombianAddressFormatter.format("Carrera 4", "5-27"));
        assertEquals("Avenida Calle 5", ColombianAddressFormatter.format("Avenida Calle 5", null));
        assertEquals("Avenida Carrera 30", ColombianAddressFormatter.format("Ak 30", " "));
        assertEquals("Diagonal 16 # 20-05", ColombianAddressFormatter.format("Dg 16", "# 20-05"));
        assertEquals("Calle 6 # 5", ColombianAddressFormatter.format("Calle 6", "5"));
        assertNull(ColombianAddressFormatter.format(null, "10 20"));
    }

    @Test
    void recognizesTheRoadTypedByTheUser() {
        ColombianAddressFormatter.RoadRef calle5 = ColombianAddressFormatter.parseRoad("Calle 5 38 25").orElseThrow();
        assertEquals("Calle 5", calle5.text());
        assertTrue(calle5.matches("Avenida Calle 5"));
        assertTrue(calle5.matches("Calle 5"));
        assertFalse(calle5.matches("Calle 54"));
        assertFalse(calle5.matches("Carrera 5"));

        ColombianAddressFormatter.RoadRef cra4 = ColombianAddressFormatter.parseRoad("Cra 4 6 20").orElseThrow();
        assertEquals("Carrera 4", cra4.text());
        assertTrue(cra4.matches("Carrera 4N"));
        assertFalse(cra4.matches("Carrera 40"));
        assertFalse(cra4.matches(null));

        assertEquals("Avenida Carrera 30", ColombianAddressFormatter.parseRoad("Ak 30").orElseThrow().text());
        assertEquals("Calle 18A", ColombianAddressFormatter.parseRoad("calle 18a 20").orElseThrow().text());
        assertTrue(ColombianAddressFormatter.parseRoad("Unicentro Pasto").isEmpty());
        assertTrue(ColombianAddressFormatter.parseRoad("Hotel 5").isEmpty());
    }

    @Test
    void searchTextDropsSymbolsThatConfuseTheGeocoder() {
        assertEquals("Calle 6 5 80", ColombianAddressFormatter.toSearchText("Calle 6 # 5-80"));
        assertEquals("Carrera 27 18 30, Pasto", ColombianAddressFormatter.toSearchText("Carrera 27 #18-30, Pasto"));
        assertEquals("Cra 4 6 20", ColombianAddressFormatter.toSearchText("Cra 4 No. 6 - 20"));
        assertEquals("Calle 13 18A 40", ColombianAddressFormatter.toSearchText("Calle 13 N° 18A-40"));
    }
}
