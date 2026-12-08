package com.appdiev.ApiRest.models;

import java.math.BigDecimal;


import com.appdiev.ApiRest.models.id.OrderHasProductId;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.time.LocalDateTime;

@Entity
@Table(name = "order_has_product")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class OrderHasProduct {

    @EmbeddedId
    private OrderHasProductId id = new OrderHasProductId();

    @ManyToOne
    @MapsId("idProduct")
    @JoinColumn(name = "id_product")
    private Product product;


    // excluido de toString/equals/hashCode para no recorrer Order -> orderHasProducts -> Order ...
    @ManyToOne
    @MapsId("idOrder")
    @JoinColumn(name = "id_order")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Order order;


    private Long quantity;

    // precio unitario al comprar: si el producto cambia de precio la factura no cambia
    @Column(name = "price", precision = 14, scale = 2)
    private BigDecimal price;

    // IVA aplicado a esta línea (no cambia si luego cambia la tarifa)
    @Column(name = "tax_rate", precision = 5, scale = 2)
    private BigDecimal taxRate;

    @Column(name = "tax_amount", precision = 14, scale = 2)
    private BigDecimal taxAmount;

    @Column(name = "discount", precision = 14, scale = 2)
    private BigDecimal discount;

    @Column(name = "unit_cost", precision = 14, scale = 2)
    private BigDecimal unitCost;

    // comprado en preventa: descuenta cupo de preventa, no stock de bodega
    @Column(name = "presale", columnDefinition = "BIT(1) NOT NULL DEFAULT 0")
    private boolean presale;

    @Column(name="created_at",nullable = false, updatable = false)
    private LocalDateTime createdAT = LocalDateTime.now();

    @Column(name="updated_at",nullable = false)
    private LocalDateTime updateAT = LocalDateTime.now();

    @PreUpdate
    public void onUpdate(){
        this.updateAT = LocalDateTime.now();
    }

}
