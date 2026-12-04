package com.appdiev.ApiRest.models;


import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "address")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class Address {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;


    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_user", nullable = false)
    private User user;

    @Column(length = 255, nullable = false)
    private String address;

    // ya no se pide en la app (llega de Google cuando lo hay); se conserva por las direcciones existentes
    @Column(length = 255, nullable = false)
    private String neighborhood;

    // DIVIPOLA (DANE) y coordenadas del marcador. Columnas opcionales: las direcciones anteriores quedan en NULL
    @Column(name = "department_code", length = 2)
    private String departmentCode;

    @Column(name = "department", length = 100)
    private String department;

    @Column(name = "municipality_code", length = 5)
    private String municipalityCode;

    @Column(name = "municipality", length = 100)
    private String municipality;

    @Column(name = "latitude")
    private Double latitude;

    @Column(name = "longitude")
    private Double longitude;

    @Column(name="created_at",nullable = false, updatable = false)
    private LocalDateTime createdAT = LocalDateTime.now();

    @Column(name="updated_at",nullable = false)
    private LocalDateTime updateAT = LocalDateTime.now();

    @PreUpdate
    public void onUpdate(){
        this.updateAT = LocalDateTime.now();
    }

}
