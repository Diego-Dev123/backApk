package com.appdiev.ApiRest.models;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

// tienda o punto donde el cliente recoge su pedido
@Entity
@Table(name = "pickup_points")
@Data
@NoArgsConstructor
public class PickupPoint {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 120, nullable = false)
    private String name;

    @Column(length = 255, nullable = false)
    private String address;

    @Column(length = 120)
    private String city;

    private Double lat;
    private Double lng;

    // texto libre: "Lun a vie 9:00-18:00 · Sáb 9:00-13:00"
    @Column(length = 500)
    private String schedule;

    @Column(length = 20)
    private String phone;

    @Column(length = 500)
    private String instructions;

    @Column(name = "active", columnDefinition = "BIT(1) NOT NULL DEFAULT 1")
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
