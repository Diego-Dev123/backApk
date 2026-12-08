package com.appdiev.ApiRest.controllers;

import com.appdiev.ApiRest.services.CartService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

// carrito del usuario autenticado
@RestController
@RequestMapping("/cart")
@RequiredArgsConstructor
public class CartController {

    private final CartService service;

    @GetMapping
    public ResponseEntity<?> mine() {
        return ResponseEntity.ok(service.mine());
    }

    // body: {"quantity": 2}; 0 lo quita
    @PutMapping("/{productId}")
    public ResponseEntity<?> set(@PathVariable Long productId, @RequestBody Map<String, Integer> body) {
        return ResponseEntity.ok(service.setQuantity(productId, body == null ? null : body.get("quantity")));
    }

    @DeleteMapping("/{productId}")
    public ResponseEntity<?> remove(@PathVariable Long productId) {
        return ResponseEntity.ok(service.remove(productId));
    }

    @DeleteMapping
    public ResponseEntity<?> clear() {
        service.clear();
        return ResponseEntity.ok(true);
    }
}
