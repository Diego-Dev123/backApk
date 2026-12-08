package com.appdiev.ApiRest.models;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

// sesión iniciada en un dispositivo; el JWT lleva su id en el claim "sid"
@Entity
@Table(name = "user_sessions", indexes = @Index(name = "ix_session_user", columnList = "id_user"))
@Data
@NoArgsConstructor
public class UserSession {

    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "id_user", nullable = false)
    private Long userId;

    @Column(length = 120)
    private String device;

    @Column(length = 60)
    private String ip;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "last_seen_at")
    private LocalDateTime lastSeenAt = LocalDateTime.now();

    @Column(name = "expires_at")
    private LocalDateTime expiresAt;

    @Column(name = "revoked_at")
    private LocalDateTime revokedAt;

    public boolean isLive() {
        return revokedAt == null && (expiresAt == null || expiresAt.isAfter(LocalDateTime.now()));
    }
}
