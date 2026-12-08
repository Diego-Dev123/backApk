package com.appdiev.ApiRest.controllers;

import com.appdiev.ApiRest.dto.support.SupportDtos;
import com.appdiev.ApiRest.services.support.SupportService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

// chat de soporte: el historial y el envío van por REST; el WebSocket solo avisa
@RestController
@RequestMapping("/support")
public class SupportController {

    private final SupportService service;

    public SupportController(SupportService service) {
        this.service = service;
    }

    @GetMapping("/conversation")
    public SupportDtos.Conversation mine() {
        return service.mine();
    }

    // bandeja del admin (restringido en SecurityConfig)
    @GetMapping("/conversations")
    public List<SupportDtos.Conversation> inbox() {
        return service.inbox();
    }

    @GetMapping("/conversations/{id}/messages")
    public List<SupportDtos.Message> history(@PathVariable Long id,
                                             @RequestParam(required = false) Long before,
                                             @RequestParam(required = false) Long after) {
        return service.history(id, before, after);
    }

    @PostMapping("/conversations/{id}/messages")
    public SupportDtos.Message send(@PathVariable Long id, @RequestBody SupportDtos.SendRequest request) {
        return service.send(id, request);
    }

    @PostMapping(value = "/conversations/{id}/images", consumes = "multipart/form-data")
    public SupportDtos.Message image(@PathVariable Long id, @RequestParam("file") MultipartFile file,
                                     @RequestParam(value = "caption", required = false) String caption) {
        return service.sendImage(id, file, caption);
    }

    @PutMapping("/conversations/{id}/read")
    public ResponseEntity<Void> read(@PathVariable Long id) {
        service.markRead(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/unread")
    public SupportDtos.Unread unread() {
        return service.unread();
    }
}
