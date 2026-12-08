package com.appdiev.ApiRest.controllers;

import com.appdiev.ApiRest.dto.returns.ReturnDtos;
import com.appdiev.ApiRest.services.ReturnService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
public class ReturnController {

    private final ReturnService service;

    public ReturnController(ReturnService service) {
        this.service = service;
    }

    @GetMapping("/orders/{orderId}/returnable")
    public ReturnDtos.Returnable returnable(@PathVariable Long orderId) {
        return service.returnable(orderId);
    }

    @PostMapping("/returns")
    public ResponseEntity<ReturnDtos.Response> create(@RequestBody ReturnDtos.CreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));
    }

    @PostMapping(value = "/returns/{id}/evidences", consumes = "multipart/form-data")
    public ReturnDtos.Response evidence(@PathVariable Long id, @RequestParam("file") MultipartFile file) {
        return service.addEvidence(id, file);
    }

    @GetMapping("/returns/mine")
    public List<ReturnDtos.Response> mine() {
        return service.mine();
    }

    @GetMapping("/returns/{id}")
    public ReturnDtos.Response get(@PathVariable Long id) {
        return service.get(id);
    }

    // solo ADMIN (SecurityConfig)
    @GetMapping("/returns")
    public List<ReturnDtos.Response> all(@RequestParam(required = false) String status) {
        return service.all(status);
    }

    @PutMapping("/returns/{id}/approve")
    public ReturnDtos.Response approve(@PathVariable Long id, @RequestBody(required = false) ReturnDtos.ApproveRequest request) {
        return service.approve(id, request);
    }

    @PutMapping("/returns/{id}/reject")
    public ReturnDtos.Response reject(@PathVariable Long id, @RequestBody ReturnDtos.RejectRequest request) {
        return service.reject(id, request);
    }

    @PostMapping("/orders/{orderId}/refunds")
    public ReturnDtos.Refund refund(@PathVariable Long orderId, @RequestBody ReturnDtos.RefundRequest request) {
        return service.refundOrder(orderId, request);
    }

    @GetMapping("/orders/{orderId}/refunds")
    public List<ReturnDtos.Refund> refunds(@PathVariable Long orderId) {
        return service.refundsOf(orderId);
    }
}
