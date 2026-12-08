package com.appdiev.ApiRest.models;

import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "coupons")
@Data
@NoArgsConstructor
public class Coupon {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // siempre en mayúsculas
    @Column(length = 40, nullable = false, unique = true)
    private String code;

    @Column(length = 255)
    private String description;

    // PERCENT o FIXED
    @Column(length = 10, nullable = false)
    private String type;

    @Column(name = "discount_value", precision = 14, scale = 2, nullable = false)
    private BigDecimal value;

    // tope del descuento porcentual; opcional
    @Column(name = "max_discount", precision = 14, scale = 2)
    private BigDecimal maxDiscount;

    @Column(name = "min_purchase", precision = 14, scale = 2)
    private BigDecimal minPurchase;

    @Column(name = "max_uses")
    private Integer maxUses;

    @Column(name = "max_uses_per_user")
    private Integer maxUsesPerUser;

    @Column(name = "starts_at")
    private LocalDateTime startsAt;

    @Column(name = "expires_at")
    private LocalDateTime expiresAt;

    @Column(nullable = false)
    private boolean active = true;

    // vacíos = aplica a todo
    @ManyToMany
    @JoinTable(name = "coupon_products", joinColumns = @JoinColumn(name = "id_coupon"), inverseJoinColumns = @JoinColumn(name = "id_product"))
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Set<Product> products = new HashSet<>();

    @ManyToMany
    @JoinTable(name = "coupon_categories", joinColumns = @JoinColumn(name = "id_coupon"), inverseJoinColumns = @JoinColumn(name = "id_category"))
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Set<Category> categories = new HashSet<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;
}
