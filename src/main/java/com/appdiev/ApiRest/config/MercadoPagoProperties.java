package com.appdiev.ApiRest.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

// token y URL pública salen de application.yml (fuera de git), nunca del código
@Component
public class MercadoPagoProperties {

    private final String accessToken;
    private final String publicUrl;

    public MercadoPagoProperties(
            @Value("${mercadopago.access-token:}") String accessToken,
            @Value("${mercadopago.public-url:}") String publicUrl) {
        this.accessToken = accessToken == null ? "" : accessToken.trim();
        // sin "/" final para armar las rutas
        this.publicUrl = publicUrl == null ? "" : publicUrl.trim().replaceAll("/+$", "");
    }

    public String accessToken() {
        return accessToken;
    }

    public String publicUrl() {
        return publicUrl;
    }

    public boolean isConfigured() {
        return !accessToken.isEmpty() && !publicUrl.isEmpty();
    }
}
