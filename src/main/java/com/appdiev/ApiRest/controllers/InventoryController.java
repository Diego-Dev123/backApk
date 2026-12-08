package com.appdiev.ApiRest.controllers;

import com.appdiev.ApiRest.dto.inventory.AdjustStockRequest;
import com.appdiev.ApiRest.services.InventoryService;
import com.appdiev.ApiRest.services.OrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

// solo ADMIN (SecurityConfig)
@RestController
@RequestMapping("/inventory")
@RequiredArgsConstructor
public class InventoryController {

    private final InventoryService inventoryService;
    private final OrderService orderService;

    @GetMapping
    public ResponseEntity<?> list(@RequestParam(defaultValue = "false") boolean low) {
        return ResponseEntity.ok(inventoryService.list(low));
    }

    @GetMapping("/{productId}/movements")
    public ResponseEntity<?> movements(@PathVariable Long productId) {
        return ResponseEntity.ok(inventoryService.movements(productId));
    }

    @PutMapping("/{productId}")
    public ResponseEntity<?> adjust(@PathVariable Long productId, @RequestBody AdjustStockRequest request) {
        return ResponseEntity.ok(inventoryService.adjust(productId, request, orderService.currentUser().getId()));
    }
}
