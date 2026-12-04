package com.appdiev.ApiRest.dto.geo.mapper;

import com.appdiev.ApiRest.dto.geo.GeoPlaceResponse;
import com.appdiev.ApiRest.dto.geo.geoapify.GeoapifyResponse.Result;
import com.appdiev.ApiRest.utils.ColombianAddressFormatter;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Convierte un resultado de Geoapify en el formato propio de la API (GeoPlaceResponse). */
public final class GeoapifyResultMapper {

    private GeoapifyResultMapper() {
    }

    // Caja que contiene todo el territorio colombiano, incluido el archipiélago de San Andrés
    public static final double MIN_LAT = -4.3;
    public static final double MAX_LAT = 13.6;
    public static final double MIN_LNG = -82.0;
    public static final double MAX_LNG = -66.8;

    // en la geocodificación inversa, una placa a más de esto del punto no describe el punto elegido
    private static final double MAX_HOUSE_DISTANCE_M = 40;

    // nombres oficiales de los departamentos (DIVIPOLA): el proveedor a veces los trae sin tildes ("Narino")
    private static final List<String> DEPARTMENTS = List.of(
            "Amazonas", "Antioquia", "Arauca", "Archipiélago de San Andrés, Providencia y Santa Catalina",
            "Atlántico", "Bogotá, D.C.", "Bolívar", "Boyacá", "Caldas", "Caquetá", "Casanare", "Cauca", "Cesar",
            "Chocó", "Córdoba", "Cundinamarca", "Guainía", "Guaviare", "Huila", "La Guajira", "Magdalena", "Meta",
            "Nariño", "Norte de Santander", "Putumayo", "Quindío", "Risaralda", "Santander", "Sucre", "Tolima",
            "Valle del Cauca", "Vaupés", "Vichada");
    private static final Map<String, String> DEPARTMENTS_BY_KEY = DEPARTMENTS.stream()
            .collect(Collectors.toMap(GeoapifyResultMapper::normalize, Function.identity()));

    private static final Pattern CITY_PREFIX = Pattern.compile(
            "(?i)^(per[ií]metro urbano|zona urbana|cabecera municipal|casco urbano)( de)?\\s+");
    private static final Pattern CITY_SUFFIX = Pattern.compile("(?i)\\s*(\\(zona urbana\\)|zona urbana|ciudad)$");
    // condados que no son municipios: provincias, subregiones o puntos cardinales ("Sur" en Cali y Yumbo)
    private static final Pattern NOT_A_MUNICIPALITY = Pattern.compile(
            "(?i)^(exprovincia|provincia|subregi[oó]n|regi[oó]n|comuna|localidad|rap)\\b.*|"
                    + "^(norte|sur|centro|oriente|occidente|nororiente|noroccidente|suroriente|suroccidente|centro sur|centro norte)$");

    public static Optional<GeoPlaceResponse> toPlace(Result r, boolean reverse) {
        if (r == null || r.lat() == null || r.lon() == null) return Optional.empty();
        if (!"co".equalsIgnoreCase(r.countryCode())) return Optional.empty();
        if (!insideColombia(r.lat(), r.lon())) return Optional.empty();

        String type = r.resultType() == null ? "unknown" : r.resultType().toLowerCase(Locale.ROOT);
        String street = ColombianAddressFormatter.formatStreet(r.street());
        String houseNumber = ColombianAddressFormatter.formatHouseNumber(r.housenumber());
        // una placa lejana pertenece a otro predio: se conserva solo la vía
        if (reverse && houseNumber != null && r.distance() != null && r.distance() > MAX_HOUSE_DISTANCE_M) {
            houseNumber = null;
        }
        String address = street == null ? null : (houseNumber == null ? street : street + " # " + houseNumber);

        List<String> localityNames = localityNames(r);
        String municipality = localityNames.isEmpty() ? null : localityNames.get(0);
        String department = canonicalDepartment(r.state(), localityNames);

        String name = blankToNull(r.name());
        boolean isPlace = type.equals("amenity") || (name != null && street != null && !sameText(name, r.street()) && !sameText(name, street));
        if (!isPlace) name = type.equals("city") ? name : null;

        String neighborhood = firstUseful(Arrays.asList(r.neighbourhood(), r.suburb(), r.district()), street, name, municipality);

        String precision;
        if (houseNumber != null) precision = "building";
        else if (street != null && Set.of("street", "building", "amenity").contains(type)) precision = "street";
        else precision = "area";

        String label;
        if (isPlace && name != null) label = name;
        else if (address != null) label = address;
        else label = firstNonBlank(name, municipality, r.addressLine1(), department);
        if (label == null) return Optional.empty();

        LinkedHashSet<String> detailParts = new LinkedHashSet<>();
        if (isPlace && address != null) detailParts.add(address);
        if (neighborhood != null) detailParts.add(neighborhood);
        if (municipality != null && !sameText(municipality, label)) detailParts.add(municipality);
        if (department != null && !sameText(department, municipality) && !sameText(department, label)) detailParts.add(department);
        String detail = detailParts.isEmpty() ? null : String.join(", ", detailParts);

        Double confidence = r.rank() == null ? null : r.rank().confidence();
        return Optional.of(new GeoPlaceResponse(label, detail, address, isPlace ? name : null, street, houseNumber,
                neighborhood, municipality, localityNames, department, "co", r.lat(), r.lon(), precision,
                confidence, reverse ? r.distance() : null));
    }

    public static boolean insideColombia(double lat, double lng) {
        return lat >= MIN_LAT && lat <= MAX_LAT && lng >= MIN_LNG && lng <= MAX_LNG;
    }

    /** ¿El lugar pertenece al municipio indicado? Compara sin tildes y tolera "Santiago de Cali" frente a "Cali". */
    public static boolean matchesMunicipality(GeoPlaceResponse place, String municipality) {
        if (municipality == null || municipality.isBlank() || place.localityNames() == null) return false;
        String wanted = normalize(municipality);
        for (String candidate : place.localityNames()) {
            String name = normalize(candidate);
            if (name.isEmpty()) continue;
            if (name.equals(wanted) || name.endsWith(" " + wanted) || wanted.endsWith(" " + name)) return true;
        }
        return false;
    }

    // "Bogotá, D.C." -> "bogota d c"
    public static String normalize(String text) {
        if (text == null) return "";
        return Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9 ]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    static List<String> localityNames(Result r) {
        LinkedHashSet<String> names = new LinkedHashSet<>();
        String city = cleanCity(r.city());
        if (city != null) names.add(city);
        String county = blankToNull(r.county());
        if (county != null && !NOT_A_MUNICIPALITY.matcher(county.trim()).matches()) names.add(county.trim());
        if (r.city() != null && !r.city().isBlank()) names.add(r.city().trim());
        // sin duplicados que solo difieren en tildes o mayúsculas
        List<String> out = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (String name : names) if (seen.add(normalize(name))) out.add(name);
        return out;
    }

    static String cleanCity(String city) {
        String value = blankToNull(city);
        if (value == null) return null;
        value = CITY_PREFIX.matcher(value).replaceFirst("");
        value = CITY_SUFFIX.matcher(value).replaceFirst("").trim();
        return value.isEmpty() ? null : value;
    }

    static String canonicalDepartment(String state, List<String> localityNames) {
        String key = normalize(state);
        boolean bogota = localityNames.stream().map(GeoapifyResultMapper::normalize).anyMatch(n -> n.startsWith("bogota"));
        if (bogota) return "Bogotá, D.C.";
        if (key.isEmpty()) return null;
        String exact = DEPARTMENTS_BY_KEY.get(key);
        if (exact != null) return exact;
        if (key.contains("san andres")) return DEPARTMENTS.get(3);
        // regiones administrativas (RAP) o "Distrito Especial": no identifican el departamento
        if (key.startsWith("rap ") || key.startsWith("distrito")) return null;
        return state.trim();
    }

    private static String firstUseful(List<String> values, String... exclude) {
        for (String value : values) {
            String v = blankToNull(value);
            if (v == null) continue;
            boolean repeated = false;
            for (String other : exclude) if (sameText(v, other)) repeated = true;
            if (!repeated) return v;
        }
        return null;
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) if (v != null && !v.isBlank()) return v.trim();
        return null;
    }

    private static boolean sameText(String a, String b) {
        return a != null && b != null && normalize(a).equals(normalize(b));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
