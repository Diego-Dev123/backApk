package com.appdiev.ApiRest.models;

import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.math.BigDecimal;
import java.time.LocalDateTime;

// reembolso hecho en Mercado Pago (total o parcial)
@Entity
@Table(name = "order_refunds")
@Data
@NoArgsConstructor
public class OrderRefund {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_order", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Order order;

    @Column(name = "id_return")
    private Long returnId;

    @Column(name = "mp_refund_id")
    private Long mpRefundId;

    @Column(name = "mp_payment_id")
    private Long mpPaymentId;

    @Column(precision = 14, scale = 2, nullable = false)
    private BigDecimal amount;

    // costo de lo que volvió a bodega (se descuenta de los costos del reporte)
    @Column(name = "restocked_cost", precision = 14, scale = 2)
    private BigDecimal restockedCost = BigDecimal.ZERO;

    @Column(length = 40)
    private String status;

    @Column(length = 255)
    private String reason;

    // pago de prueba (sandbox de Mercado Pago)
    @Column(name = "test_mode", columnDefinition = "BIT(1) NOT NULL DEFAULT 0")
    private boolean testMode;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
