package com.appdiev.ApiRest.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Configuración de Geoapify. La clave se lee de application.yml (archivo fuera de git) o de la variable
 * de entorno GEOAPIFY_API_KEY; nunca se envía a la app ni se escribe en los logs.
 */
@Component
public class GeoapifyProperties {

    private final String apiKey;
    private final int dailyCreditBudget;
    private final int userGeocodingPerMinute;
    private final int userMapRequestsPerMinute;

    public GeoapifyProperties(
            @Value("${geoapify.api-key:}") String apiKey,
            // el plan gratuito trae 3.000 créditos diarios; se deja margen para no pasarse
            @Value("${geoapify.daily-credit-budget:2700}") int dailyCreditBudget,
            @Value("${geoapify.user-geocoding-per-minute:40}") int userGeocodingPerMinute,
            @Value("${geoapify.user-map-requests-per-minute:1200}") int userMapRequestsPerMinute) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.dailyCreditBudget = dailyCreditBudget;
        this.userGeocodingPerMinute = userGeocodingPerMinute;
        this.userMapRequestsPerMinute = userMapRequestsPerMinute;
    }

    public String apiKey() {
        return apiKey;
    }

    public boolean isConfigured() {
        return !apiKey.isEmpty();
    }

    public int dailyCreditBudget() {
        return dailyCreditBudget;
    }

    public int userGeocodingPerMinute() {
        return userGeocodingPerMinute;
    }

    public int userMapRequestsPerMinute() {
        return userMapRequestsPerMinute;
    }
}
