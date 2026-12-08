package com.appdiev.ApiRest.models;

import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.math.BigDecimal;

@Entity
@Table(name = "return_items")
@Data
@NoArgsConstructor
public class ReturnItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_return", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private ReturnRequest returnRequest;

    @ManyToOne
    @JoinColumn(name = "id_product", nullable = false)
    private Product product;

    private int quantity;

    // precio pagado por unidad (con IVA y descuento repartido)
    @Column(name = "unit_paid", precision = 14, scale = 2)
    private BigDecimal unitPaid;

    @Column(name = "unit_cost", precision = 14, scale = 2)
    private BigDecimal unitCost;
}
