package com.appdiev.ApiRest.models;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

// historial de cada cambio de stock
@Entity
@Table(name = "inventory_movements", indexes = @Index(name = "idx_mov_product", columnList = "id_product, created_at"))
@Data
@NoArgsConstructor
public class InventoryMovement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_product", nullable = false)
    private Product product;

    // ENTRADA, AJUSTE, RESERVA, LIBERACION, VENTA, DEVOLUCION
    @Column(length = 20, nullable = false)
    private String type;

    // positivo suma, negativo resta (sobre stock o reservado según el tipo)
    @Column(nullable = false)
    private int quantity;

    @Column(name = "stock_after")
    private Integer stockAfter;

    @Column(name = "reserved_after")
    private Integer reservedAfter;

    @Column(length = 255)
    private String reason;

    @Column(name = "id_order")
    private Long orderId;

    @Column(name = "id_user")
    private Long userId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
