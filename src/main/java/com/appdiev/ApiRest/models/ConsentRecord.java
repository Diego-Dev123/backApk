package com.appdiev.ApiRest.models;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

// historial de autorizaciones de tratamiento de datos (Ley 1581 de 2012): prueba de qué aceptó y cuándo
@Entity
@Table(name = "consent_records", indexes = @Index(name = "ix_consent_user", columnList = "id_user"))
@Data
@NoArgsConstructor
public class ConsentRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "id_user", nullable = false)
    private Long userId;

    // PRIVACY_POLICY, MARKETING, PERSONALIZATION, ANALYTICS, PUSH_PROMOS
    @Column(length = 40, nullable = false)
    private String type;

    private boolean granted;

    @Column(length = 60)
    private String ip;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
