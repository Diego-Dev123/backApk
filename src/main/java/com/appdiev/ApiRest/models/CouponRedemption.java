package com.appdiev.ApiRest.models;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

// uso de un cupón por pedido; RESERVED mientras se paga, USED al aprobarse, RELEASED si expira
@Entity
@Table(name = "coupon_redemptions", uniqueConstraints = @UniqueConstraint(name = "uk_redemption_order", columnNames = "id_order"))
@Data
@NoArgsConstructor
public class CouponRedemption {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_coupon", nullable = false)
    private Coupon coupon;

    @Column(name = "id_user", nullable = false)
    private Long userId;

    @Column(name = "id_order", nullable = false)
    private Long orderId;

    @Column(precision = 14, scale = 2, nullable = false)
    private BigDecimal amount;

    @Column(length = 10, nullable = false)
    private String status = "RESERVED";

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
