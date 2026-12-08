package com.appdiev.ApiRest.services;

import com.appdiev.ApiRest.models.AuditLog;
import com.appdiev.ApiRest.models.User;
import com.appdiev.ApiRest.repositories.AuditLogRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

// registro de auditoría; se guarda en la misma transacción del cambio (si se deshace, no queda rastro falso)
@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);
    private final AuditLogRepository repository;
    private final ObjectMapper mapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    public AuditService(AuditLogRepository repository) {
        this.repository = repository;
    }

    // DTO u objeto -> mapa plano para guardar y comparar
    @SuppressWarnings("unchecked")
    public Map<String, Object> snapshot(Object value) {
        if (value == null) return null;
        try {
            return new TreeMap<>(mapper.convertValue(value, Map.class));
        } catch (IllegalArgumentException e) {
            return Map.of("value", String.valueOf(value));
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(String action, String entity, Object entityId, Object before, Object after) {
        Map<String, Object> old = before instanceof Map<?, ?> m ? castMap(m) : snapshot(before);
        Map<String, Object> neu = after instanceof Map<?, ?> m ? castMap(m) : snapshot(after);
        // en ediciones solo se guardan los campos que cambiaron
        if (old != null && neu != null) {
            Map<String, Object> o = new TreeMap<>(), n = new TreeMap<>();
            for (String k : neu.keySet()) {
                if (!Objects.equals(old.get(k), neu.get(k)) && !k.equals("updated_at")) {
                    o.put(k, old.get(k));
                    n.put(k, neu.get(k));
                }
            }
            if (n.isEmpty() && "UPDATE".equals(action)) return;
            old = o;
            neu = n;
        }
        // la auditoría es solo de lo que hace un administrador (clientes y procesos automáticos no se registran)
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean admin = auth != null && auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        if (!admin || !(auth.getPrincipal() instanceof User u)) return;
        AuditLog entry = new AuditLog();
        entry.setActorId(u.getId());
        entry.setActorEmail(u.getEmail());
        entry.setAction(action);
        entry.setEntity(entity);
        entry.setEntityId(entityId == null ? null : String.valueOf(entityId));
        entry.setOldValues(json(old));
        entry.setNewValues(json(neu));
        repository.save(entry);
    }

    @Transactional(readOnly = true)
    public Object search(String entity, String action, String actor, LocalDate from, LocalDate to, int page) {
        return repository.search(blank(entity), blank(action), blank(actor),
                from == null ? null : from.atStartOfDay(), to == null ? null : to.plusDays(1).atStartOfDay(),
                PageRequest.of(Math.max(0, page), 50)).map(a -> Map.of(
                "id", a.getId(),
                "actor", a.getActorEmail() == null ? "" : a.getActorEmail(),
                "action", a.getAction(),
                "entity", a.getEntity(),
                "entity_id", a.getEntityId() == null ? "" : a.getEntityId(),
                "old_values", a.getOldValues() == null ? "" : a.getOldValues(),
                "new_values", a.getNewValues() == null ? "" : a.getNewValues(),
                "created_at", a.getCreatedAt().toString()
        )).getContent();
    }

    private String json(Map<String, Object> value) {
        if (value == null) return null;
        try {
            return mapper.writeValueAsString(value);
        } catch (Exception e) {
            log.warn("No se pudo serializar auditoría: {}", e.getMessage());
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> castMap(Map<?, ?> m) {
        return new TreeMap<>((Map<String, Object>) m);
    }

    private static String blank(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }
}
