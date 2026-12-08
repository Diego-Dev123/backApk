package com.appdiev.ApiRest.repositories;

import com.appdiev.ApiRest.models.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    // filtros opcionales (null = todos); solo acciones hechas por administradores
    @Query("SELECT a FROM AuditLog a WHERE a.actorId IN (SELECT uhr.user.id FROM UserHasRoles uhr WHERE uhr.role.id = 'ADMIN') " +
            "AND (:entity IS NULL OR a.entity = :entity) AND (:action IS NULL OR a.action = :action) " +
            "AND (:actor IS NULL OR LOWER(a.actorEmail) LIKE LOWER(CONCAT('%', :actor, '%'))) " +
            "AND (:from IS NULL OR a.createdAt >= :from) AND (:to IS NULL OR a.createdAt < :to) ORDER BY a.createdAt DESC")
    Page<AuditLog> search(String entity, String action, String actor, LocalDateTime from, LocalDateTime to, Pageable pageable);
}
