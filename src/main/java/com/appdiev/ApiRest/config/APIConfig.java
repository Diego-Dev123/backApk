package com.appdiev.ApiRest.config;

public class APIConfig {

    // URL pública del backend con "/" al final: arma los enlaces de imágenes (/uploads/...).
    // En despliegue se define con la variable de entorno APP_PUBLIC_URL (p. ej. https://api.midominio.com/)
    public static final String BASE_URL = normalize(firstNonBlank(
            System.getenv("APP_PUBLIC_URL"), System.getProperty("app.public-url"), "http://127.0.0.1:3000/"));

    private static String firstNonBlank(String... values) {
        for (String v : values) if (v != null && !v.isBlank()) return v.trim();
        return "";
    }

    private static String normalize(String url) {
        return url.endsWith("/") ? url : url + "/";
    }
}
