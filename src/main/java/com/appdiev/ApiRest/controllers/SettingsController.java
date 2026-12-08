package com.appdiev.ApiRest.controllers;

import com.appdiev.ApiRest.dto.settings.StoreSettingsDto;
import com.appdiev.ApiRest.models.StoreSettings;
import com.appdiev.ApiRest.services.StoreSettingsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

// GET con sesión; PUT solo ADMIN (SecurityConfig)
@RestController
@RequestMapping("/settings/store")
@RequiredArgsConstructor
public class SettingsController {

    private final StoreSettingsService service;

    @GetMapping
    public ResponseEntity<StoreSettingsDto> get() {
        return ResponseEntity.ok(toDto(service.get()));
    }

    @PutMapping
    public ResponseEntity<StoreSettingsDto> update(@RequestBody StoreSettingsDto body) {
        return ResponseEntity.ok(toDto(service.update(body.generalTaxRate(), body.reservationMinutes())));
    }

    private StoreSettingsDto toDto(StoreSettings s) {
        return new StoreSettingsDto(s.getGeneralTaxRate(), s.getReservationMinutes());
    }
}
