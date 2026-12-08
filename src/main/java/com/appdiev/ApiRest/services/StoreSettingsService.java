package com.appdiev.ApiRest.services;

import com.appdiev.ApiRest.models.StoreSettings;
import com.appdiev.ApiRest.repositories.StoreSettingsRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class StoreSettingsService {

    private final StoreSettingsRepository repository;
    private final AuditService audit;

    @org.springframework.cache.annotation.Cacheable(cacheNames = com.appdiev.ApiRest.config.CacheConfig.SETTINGS, key = "'store'")
    @Transactional
    public StoreSettings get() {
        return repository.findById(1L).orElseGet(() -> repository.save(new StoreSettings()));
    }

    // solo ADMIN; cambia la tarifa para pedidos nuevos (los viejos guardan la suya)
    // cambia la tarifa: los precios con IVA del catálogo también cambian
    @org.springframework.cache.annotation.Caching(evict = {
            @org.springframework.cache.annotation.CacheEvict(cacheNames = com.appdiev.ApiRest.config.CacheConfig.SETTINGS, allEntries = true),
            @org.springframework.cache.annotation.CacheEvict(cacheNames = com.appdiev.ApiRest.config.CacheConfig.CATALOG, allEntries = true)
    })
    @Transactional
    public StoreSettings update(BigDecimal generalTaxRate, Integer reservationMinutes) {
        StoreSettings settings = get();
        java.util.Map<String, Object> before = java.util.Map.of("general_tax_rate", settings.getGeneralTaxRate(),
                "reservation_minutes", settings.getReservationMinutes());
        if (generalTaxRate != null) {
            if (generalTaxRate.signum() < 0 || generalTaxRate.compareTo(new BigDecimal("100")) >= 0) {
                throw new IllegalArgumentException("Tarifa de IVA no válida");
            }
            settings.setGeneralTaxRate(generalTaxRate);
        }
        if (reservationMinutes != null) {
            if (reservationMinutes < 5 || reservationMinutes > 1440) {
                throw new IllegalArgumentException("La reserva debe durar entre 5 y 1440 minutos");
            }
            settings.setReservationMinutes(reservationMinutes);
        }
        settings.setUpdatedAt(LocalDateTime.now());
        audit.record("UPDATE", "SETTINGS", 1, before, java.util.Map.of("general_tax_rate", settings.getGeneralTaxRate(),
                "reservation_minutes", settings.getReservationMinutes()));
        return repository.save(settings);
    }
}
