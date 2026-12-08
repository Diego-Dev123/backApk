package com.appdiev.ApiRest.models;

import java.math.BigDecimal;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "products")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;


    @ManyToOne
    @JoinColumn(name = "id_category", nullable = false)
    private Category category;

    @Column(length = 255, nullable = false)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(length = 255, nullable = true)
    private String image1;

    @Column(length = 255, nullable = true)
    private String image2;

    // precio al público (IVA incluido)
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal price;

    // costo unitario (reportes de ganancia); opcional
    @Column(name = "cost_price", precision = 14, scale = 2)
    private BigDecimal costPrice;

    // IVA propio (0, 5, 19...); null = tarifa general
    @Column(name = "tax_rate", precision = 5, scale = 2)
    private BigDecimal taxRate;

    // inventario: null = sin control (productos viejos); disponible = stock - reserved
    @Column(name = "stock")
    private Integer stock;

    @Column(name = "reserved", columnDefinition = "INT NOT NULL DEFAULT 0")
    private int reserved = 0;

    @Column(name = "sold", columnDefinition = "INT NOT NULL DEFAULT 0")
    private int sold = 0;

    @Column(name = "low_stock_threshold", columnDefinition = "INT NOT NULL DEFAULT 5")
    private int lowStockThreshold = 5;

    // bloqueo optimista además del pesimista en checkout
    @Version
    @Column(name = "version", columnDefinition = "BIGINT NOT NULL DEFAULT 0")
    private long version;

    public boolean tracksStock() {
        return stock != null;
    }

    // lanzamiento programado: antes de esta fecha se muestra como "próximamente" y no se vende
    @Column(name = "launch_at")
    private LocalDateTime launchAt;

    // preventa: precio y cupo propios entre dos fechas
    @Column(name = "presale_start_at")
    private LocalDateTime presaleStartAt;

    @Column(name = "presale_end_at")
    private LocalDateTime presaleEndAt;

    @Column(name = "presale_price", precision = 14, scale = 2)
    private BigDecimal presalePrice;

    // null = sin límite
    @Column(name = "presale_limit")
    private Integer presaleLimit;

    // unidades apartadas o vendidas en preventa
    @Column(name = "presale_taken", columnDefinition = "INT NOT NULL DEFAULT 0")
    private int presaleTaken = 0;

    // fecha estimada de despacho de la preventa
    @Column(name = "presale_ships_at")
    private java.time.LocalDate presaleShipsAt;

    public boolean inPresale() {
        LocalDateTime now = LocalDateTime.now();
        return presaleStartAt != null && presaleEndAt != null && presalePrice != null
                && !now.isBefore(presaleStartAt) && now.isBefore(presaleEndAt);
    }

    // PROXIMAMENTE, PREVENTA o DISPONIBLE
    public String phase() {
        if (inPresale()) return "PREVENTA";
        LocalDateTime now = LocalDateTime.now();
        if (launchAt != null && launchAt.isAfter(now)) return "PROXIMAMENTE";
        if (presaleStartAt != null && presaleStartAt.isAfter(now) && (launchAt == null || launchAt.isAfter(now))) return "PROXIMAMENTE";
        return "DISPONIBLE";
    }

    public BigDecimal effectivePrice() {
        return inPresale() ? presalePrice : price;
    }

    public Integer presaleLeft() {
        return presaleLimit == null ? null : Math.max(0, presaleLimit - presaleTaken);
    }

    // unidades que se pueden vender ya
    public Integer available() {
        return stock == null ? null : Math.max(0, stock - reserved);
    }

    @Column(name="created_at",nullable = false, updatable = false)
    private LocalDateTime createdAT = LocalDateTime.now();

    @Column(name="updated_at",nullable = false)
    private LocalDateTime updateAT = LocalDateTime.now();



    @Column(name = "deleted_at", nullable = true)
    private LocalDateTime deletedAt;

    @PreUpdate
    public void onUpdate(){
        this.updateAT = LocalDateTime.now();
    }


}
