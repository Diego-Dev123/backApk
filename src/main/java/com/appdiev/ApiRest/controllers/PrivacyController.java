package com.appdiev.ApiRest.controllers;

import com.appdiev.ApiRest.services.PrivacyService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
public class PrivacyController {

    private final PrivacyService service;

    public PrivacyController(PrivacyService service) {
        this.service = service;
    }

    @GetMapping("/privacy/consents")
    public PrivacyService.Consents consents() {
        return service.consents();
    }

    @PutMapping("/privacy/consents")
    public PrivacyService.Consents update(@RequestBody PrivacyService.Consents body, HttpServletRequest request) {
        return service.updateConsents(body, request);
    }

    @GetMapping("/privacy/consents/history")
    public List<PrivacyService.ConsentHistory> history() {
        return service.history();
    }

    @GetMapping("/privacy/sessions")
    public List<PrivacyService.Session> sessions() {
        return service.sessions();
    }

    @DeleteMapping("/privacy/sessions/{id}")
    public ResponseEntity<Void> close(@PathVariable String id) {
        service.closeSession(id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/privacy/sessions")
    public Map<String, Integer> closeOthers() {
        return Map.of("closed", service.closeOthers());
    }

    @PostMapping("/privacy/logout")
    public ResponseEntity<Void> logout() {
        service.logout();
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/privacy/export")
    public ResponseEntity<Map<String, Object>> export() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"mis-datos-dievapp.json\"")
                .body(service.export());
    }

    @PostMapping("/privacy/delete-account")
    public ResponseEntity<Void> delete(@RequestBody PrivacyService.DeleteRequest request) {
        service.deleteAccount(request);
        return ResponseEntity.noContent().build();
    }
}
