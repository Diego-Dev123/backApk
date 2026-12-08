package com.appdiev.ApiRest.controllers;

import com.appdiev.ApiRest.dto.review.ReviewRequest;
import com.appdiev.ApiRest.services.EngagementService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

// favoritos, reseñas y alertas; /admin/reviews solo ADMIN (SecurityConfig)
@RestController
@RequiredArgsConstructor
public class EngagementController {

    private final EngagementService service;

    @GetMapping("/favorites")
    public ResponseEntity<?> favorites() { return ResponseEntity.ok(service.favorites()); }

    @GetMapping("/favorites/ids")
    public ResponseEntity<?> favoriteIds() { return ResponseEntity.ok(service.favoriteIds()); }

    @PutMapping("/favorites/{productId}")
    public ResponseEntity<?> addFavorite(@PathVariable Long productId) { service.addFavorite(productId); return ResponseEntity.ok(true); }

    @DeleteMapping("/favorites/{productId}")
    public ResponseEntity<?> removeFavorite(@PathVariable Long productId) { service.removeFavorite(productId); return ResponseEntity.ok(true); }

    @GetMapping("/products/{productId}/reviews")
    public ResponseEntity<?> reviews(@PathVariable Long productId) { return ResponseEntity.ok(service.reviews(productId)); }

    @PostMapping("/reviews")
    public ResponseEntity<?> createReview(@RequestBody ReviewRequest request) { return ResponseEntity.ok(service.createReview(request)); }

    @GetMapping("/reviews/pending")
    public ResponseEntity<?> pending() { return ResponseEntity.ok(service.pendingReviews()); }

    @GetMapping("/stock-alerts")
    public ResponseEntity<?> alerts() { return ResponseEntity.ok(service.alertIds()); }

    @PutMapping("/stock-alerts/{productId}")
    public ResponseEntity<?> subscribe(@PathVariable Long productId) { service.subscribe(productId); return ResponseEntity.ok(true); }

    @DeleteMapping("/stock-alerts/{productId}")
    public ResponseEntity<?> unsubscribe(@PathVariable Long productId) { service.unsubscribe(productId); return ResponseEntity.ok(true); }

    @GetMapping("/admin/reviews")
    public ResponseEntity<?> adminReviews() { return ResponseEntity.ok(service.adminReviews()); }

    @PutMapping("/admin/reviews/{id}/reply")
    public ResponseEntity<?> reply(@PathVariable Long id, @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(service.reply(id, body.get("reply")));
    }

    @PutMapping("/admin/reviews/{id}/hidden")
    public ResponseEntity<?> hidden(@PathVariable Long id, @RequestParam boolean value) {
        return ResponseEntity.ok(service.setHidden(id, value));
    }
}
