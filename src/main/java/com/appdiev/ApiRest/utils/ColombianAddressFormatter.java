package com.appdiev.ApiRest.utils;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static java.util.Map.entry;

/**
 * Nomenclatura vial colombiana. Los proveedores de geocodificación devuelven formatos mezclados
 * ("Kr 25", "15 26"; "Cl 18a", "20 128"); aquí se llevan a la forma que usa la gente: "Carrera 25 # 15-26".
 * Es independiente del proveedor: solo recibe la vía y la placa.
 */
public final class ColombianAddressFormatter {

    private ColombianAddressFormatter() {
    }

    // abreviaturas habituales de los tipos de vía (catastro, Google, OpenAddresses, uso cotidiano)
    private static final Map<String, String> ROAD_TYPES = Map.ofEntries(
            entry("cl", "Calle"), entry("cll", "Calle"), entry("clle", "Calle"), entry("calle", "Calle"),
            entry("kr", "Carrera"), entry("kra", "Carrera"), entry("cra", "Carrera"), entry("cr", "Carrera"),
            entry("crr", "Carrera"), entry("carrera", "Carrera"),
            entry("ak", "Avenida Carrera"), entry("ac", "Avenida Calle"),
            entry("av", "Avenida"), entry("avda", "Avenida"), entry("avenida", "Avenida"),
            entry("tv", "Transversal"), entry("tr", "Transversal"), entry("trans", "Transversal"),
            entry("transv", "Transversal"), entry("transversal", "Transversal"),
            entry("dg", "Diagonal"), entry("diag", "Diagonal"), entry("diagonal", "Diagonal"),
            entry("cq", "Circular"), entry("circ", "Circular"), entry("circular", "Circular"),
            entry("cv", "Circunvalar"), entry("circunvalar", "Circunvalar"),
            entry("au", "Autopista"), entry("autopista", "Autopista"),
            entry("via", "Vía"), entry("vía", "Vía")
    );

    // "18a" -> "18A", "6bis" -> "6Bis": número de vía con letra
    private static final Pattern NUMBER_WITH_LETTER = Pattern.compile("^(\\d+)([a-zA-Z]{1,3})$");

    // placa: "15 26", "18A 40", "1 c 140", "59 24 sur", "5-27" -> grupo 1 = cruce, grupo 2 = metros, grupo 3 = resto
    private static final Pattern HOUSE_NUMBER = Pattern.compile(
            "^(\\d+\\s?[a-zA-Z]{0,3}(?:\\s?bis)?)\\s*[-\\s]\\s*(\\d+)(.*)$", Pattern.CASE_INSENSITIVE);

    private static final Pattern NUMBER_PREFIX = Pattern.compile("^(#|n[°º.o]?\\s*\\.?)\\s*", Pattern.CASE_INSENSITIVE);
    private static final Pattern SPACES = Pattern.compile("\\s+");

    /** "Kr 25" + "15 26" -> "Carrera 25 # 15-26". Sin vía devuelve null; sin placa devuelve solo la vía. */
    public static String format(String street, String houseNumber) {
        String road = formatStreet(street);
        if (road == null) return null;
        String number = formatHouseNumber(houseNumber);
        return number == null ? road : road + " # " + number;
    }

    public static String formatStreet(String street) {
        if (street == null || street.isBlank()) return null;
        String[] tokens = SPACES.split(street.trim());
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < tokens.length; i++) {
            String token = tokens[i];
            String key = token.replace(".", "").toLowerCase(Locale.ROOT);
            String value;
            if (i == 0 && ROAD_TYPES.containsKey(key)) {
                value = ROAD_TYPES.get(key);
            } else {
                Matcher m = NUMBER_WITH_LETTER.matcher(token);
                value = m.matches() ? m.group(1) + capitalizeSuffix(m.group(2)) : token;
            }
            if (out.length() > 0) out.append(' ');
            out.append(value);
        }
        return out.toString();
    }

    public static String formatHouseNumber(String houseNumber) {
        if (houseNumber == null || houseNumber.isBlank()) return null;
        String value = NUMBER_PREFIX.matcher(houseNumber.trim()).replaceFirst("").trim();
        if (value.isEmpty()) return null;
        Matcher m = HOUSE_NUMBER.matcher(value);
        if (!m.matches()) return SPACES.matcher(value).replaceAll(" ");
        String cross = compactCross(m.group(1));
        String rest = m.group(3).trim();
        return cross + "-" + m.group(2) + (rest.isEmpty() ? "" : " " + capitalizeWords(rest));
    }

    /**
     * Texto para el geocodificador: los signos "#", "No." y el guion de la placa confunden la búsqueda
     * ("Calle 6 # 5-80" no devuelve nada; "Calle 6 5 80" sí).
     */
    public static String toSearchText(String text) {
        if (text == null) return "";
        String value = text.replaceAll("[\\p{Cntrl}]", " ")
                .replaceAll("(?i)(^|\\s)(n[°º]|no\\.)\\s*", " ")
                .replace("#", " ")
                .replaceAll("(?<=[0-9a-zA-Z])\\s*-\\s*(?=\\d)", " ");
        return SPACES.matcher(value).replaceAll(" ").trim();
    }

    /** Vía que escribió el usuario al inicio del texto: "Cra 4 # 6-20" -> Carrera 4. */
    public record RoadRef(String type, int number, String text) {

        /** ¿La vía de un resultado ("Carrera 4N", "Avenida Calle 5") es la misma que escribió el usuario? */
        public boolean matches(String formattedStreet) {
            if (formattedStreet == null) return false;
            Matcher m = FIRST_NUMBER.matcher(formattedStreet);
            if (!m.find() || Integer.parseInt(m.group(1)) != number) return false;
            String prefix = formattedStreet.substring(0, m.start()).toLowerCase(Locale.ROOT);
            // basta el tipo principal: "Avenida Calle 5" y "Calle 5" son la misma vía
            String[] words = type.toLowerCase(Locale.ROOT).split(" ");
            return prefix.contains(words[words.length - 1]);
        }
    }

    private static final Pattern ROAD_AT_START = Pattern.compile(
            "^\\s*([a-zA-Z]{1,12}\\.?(?:\\s+[a-zA-Z]{1,8}\\.?)?)\\s*(\\d{1,3})\\s*([a-zA-Z]{0,3})\\b");
    private static final Pattern FIRST_NUMBER = Pattern.compile("(\\d+)");

    public static java.util.Optional<RoadRef> parseRoad(String text) {
        if (text == null) return java.util.Optional.empty();
        Matcher m = ROAD_AT_START.matcher(text);
        if (!m.find()) return java.util.Optional.empty();
        String type = formatStreet(m.group(1).trim());
        // solo tipos de vía conocidos ("Avenida Calle", "Carrera"...): "Hotel 5" no es una vía
        if (type == null || ROAD_TYPES.values().stream().noneMatch(type::equalsIgnoreCase)) {
            return java.util.Optional.empty();
        }
        int number = Integer.parseInt(m.group(2));
        String letter = m.group(3) == null ? "" : m.group(3).toUpperCase(Locale.ROOT);
        return java.util.Optional.of(new RoadRef(type, number, type + " " + number + letter));
    }

    // "18 a" -> "18A", "6bis" -> "6 Bis"
    private static String compactCross(String cross) {
        String value = SPACES.matcher(cross.trim()).replaceAll("");
        Matcher bis = Pattern.compile("(?i)^(\\d+[a-z]{0,3}?)(bis)$").matcher(value);
        if (bis.matches()) return compactCross(bis.group(1)) + " Bis";
        Matcher m = NUMBER_WITH_LETTER.matcher(value);
        return m.matches() ? m.group(1) + m.group(2).toUpperCase(Locale.ROOT) : value;
    }

    private static String capitalizeSuffix(String suffix) {
        if (suffix.equalsIgnoreCase("bis")) return " Bis";
        return suffix.toUpperCase(Locale.ROOT);
    }

    private static String capitalizeWords(String text) {
        StringBuilder out = new StringBuilder();
        for (String word : SPACES.split(text)) {
            if (word.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1).toLowerCase(Locale.ROOT));
        }
        return out.toString();
    }
}
