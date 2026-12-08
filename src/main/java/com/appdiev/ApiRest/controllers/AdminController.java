package com.appdiev.ApiRest.controllers;

import com.appdiev.ApiRest.services.AdminUserService;
import com.appdiev.ApiRest.services.AuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

// usuarios y auditoría: solo ADMIN (SecurityConfig)
@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminController {

    private final AdminUserService users;
    private final AuditService audit;

    @GetMapping("/users")
    public ResponseEntity<?> users(@RequestParam(required = false) String q,
                                   @RequestParam(required = false) String role,
                                   @RequestParam(required = false) Boolean active) {
        return ResponseEntity.ok(users.list(q, role, active));
    }

    @PutMapping("/users/{id}/active")
    public ResponseEntity<?> setActive(@PathVariable Long id, @RequestParam boolean value) {
        return ResponseEntity.ok(users.setActive(id, value));
    }

    @PutMapping("/users/{id}/promote")
    public ResponseEntity<?> promote(@PathVariable Long id) {
        return ResponseEntity.ok(users.promote(id));
    }

    @PutMapping("/users/{id}/revoke")
    public ResponseEntity<?> revoke(@PathVariable Long id) {
        return ResponseEntity.ok(users.revoke(id));
    }

    @GetMapping("/audit")
    public ResponseEntity<?> audit(@RequestParam(required = false) String entity,
                                   @RequestParam(required = false) String action,
                                   @RequestParam(required = false) String actor,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                   @RequestParam(defaultValue = "0") int page) {
        return ResponseEntity.ok(audit.search(entity, action, actor, from, to, page));
    }
}
