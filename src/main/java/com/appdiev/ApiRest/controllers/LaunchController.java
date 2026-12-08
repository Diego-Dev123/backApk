package com.appdiev.ApiRest.controllers;

import com.appdiev.ApiRest.dto.product.ProductResponse;
import com.appdiev.ApiRest.models.PickupPoint;
import com.appdiev.ApiRest.services.LaunchService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class LaunchController {

    private final LaunchService service;

    public LaunchController(LaunchService service) {
        this.service = service;
    }

    // PUT /products/** ya es solo ADMIN
    @PutMapping("/products/{id}/launch")
    public ProductResponse configure(@PathVariable Long id, @RequestBody LaunchService.LaunchRequest request) {
        return service.configure(id, request);
    }

    @GetMapping("/launches")
    public List<ProductResponse> upcoming() {
        return service.upcoming();
    }

    @GetMapping("/reminders/ids")
    public List<Long> reminders() {
        return service.myReminders();
    }

    @PutMapping("/reminders/{productId}")
    public ResponseEntity<Void> remind(@PathVariable Long productId) {
        service.remind(productId, true);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/reminders/{productId}")
    public ResponseEntity<Void> forget(@PathVariable Long productId) {
        service.remind(productId, false);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/pickup-points")
    public List<PickupPoint> points() {
        return service.activePoints();
    }

    // solo ADMIN (SecurityConfig)
    @GetMapping("/pickup-points/all")
    public List<PickupPoint> all() {
        return service.allPoints();
    }

    @PostMapping("/pickup-points")
    public PickupPoint create(@RequestBody PickupPoint point) {
        return service.savePoint(null, point);
    }

    @PutMapping("/pickup-points/{id}")
    public PickupPoint update(@PathVariable Long id, @RequestBody PickupPoint point) {
        return service.savePoint(id, point);
    }
}
