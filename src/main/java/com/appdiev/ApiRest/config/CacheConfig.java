package com.appdiev.ApiRest.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Duration;

/**
 * Caché en memoria (Caffeine). Lo que casi no cambia y se pide mucho no va a la BD en cada petición:
 * - catalog: listas de productos y categorías. Se vacía cuando el admin crea/edita/borra algo; el tiempo
 *   de vida corto cubre el stock que cambia con las compras (el checkout siempre revalida contra la BD).
 * - settings: tarifa general de IVA y minutos de reserva.
 * Los datos de cada usuario (carrito, pedidos, direcciones, chat) no se cachean: salen siempre de la BD.
 */
@Configuration
@EnableCaching
public class CacheConfig {

    public static final String CATALOG = "catalog";
    public static final String SETTINGS = "settings";

    @Bean
    public CacheManager cacheManager() {
        CaffeineCacheManager manager = new CaffeineCacheManager();
        manager.registerCustomCache(CATALOG, Caffeine.newBuilder()
                .expireAfterWrite(Duration.ofSeconds(30)).maximumSize(500).build());
        manager.registerCustomCache(SETTINGS, Caffeine.newBuilder()
                .expireAfterWrite(Duration.ofMinutes(10)).maximumSize(4).build());
        return manager;
    }

    // las respuestas del catálogo cambian según el rol (el admin ve el costo): parte de la llave
    public static String audience() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean admin = auth != null && auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        return admin ? "admin" : "client";
    }
}
