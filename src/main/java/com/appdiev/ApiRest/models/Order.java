package com.appdiev.ApiRest.models;

import java.math.BigDecimal;


import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "orders")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Order {


    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "id_user", nullable = false)
    private User user;

    // null en recogida en tienda
    @ManyToOne
    @JoinColumn(name = "id_address")
    private Address address;

    // ENVIO (transportadora) o RECOGIDA (en un punto de la tienda)
    @Column(name = "delivery_method", length = 20)
    private String deliveryMethod = "ENVIO";

    @ManyToOne
    @JoinColumn(name = "id_pickup_point")
    private PickupPoint pickupPoint;

    // código que el cliente muestra al recoger (también va en el QR)
    @Column(name = "pickup_code", length = 12)
    private String pickupCode;

    @Column(name = "ready_at")
    private LocalDateTime readyAt;

    // suma de reembolsos hechos
    @Column(name = "refunded_total", precision = 14, scale = 2)
    private BigDecimal refundedTotal = BigDecimal.ZERO;


    // ver OrderStatus; nace sin pagar y el webhook de Mercado Pago lo pasa a EMPACANDO
    @Column(length = 255)
    private String status = OrderStatus.PENDIENTE_PAGO.name();

    // total con los precios del momento de la compra
    @Column(name = "total", precision = 14, scale = 2)
    private BigDecimal total;

    // base sin IVA, IVA y descuento (congelados al comprar)
    @Column(name = "subtotal", precision = 14, scale = 2)
    private BigDecimal subtotal;

    @Column(name = "tax_total", precision = 14, scale = 2)
    private BigDecimal taxTotal;

    @Column(name = "discount_total", precision = 14, scale = 2)
    private BigDecimal discountTotal;

    @ManyToOne
    @JoinColumn(name = "id_coupon")
    private Coupon coupon;

    // RESERVED (pendiente de pago), COMMITTED (vendido), RELEASED (liberado), NONE
    @Column(name = "stock_state", length = 20)
    private String stockState;

    @Column(name = "reserved_until")
    private LocalDateTime reservedUntil;

    // huella del carrito: el mismo carrito pendiente reutiliza el pedido (evita duplicados)
    @Column(name = "cart_hash", length = 64)
    private String cartHash;

    // preferencia de Mercado Pago y su enlace de pago (para reintentar si no pagó)
    @Column(name = "preference_id", length = 100)
    private String preferenceId;

    @Column(name = "payment_url", length = 500)
    private String paymentUrl;

    // envío por transportadora (Interrapidísimo, Servientrega...) y número de guía
    @Column(name = "carrier", length = 100)
    private String carrier;

    @Column(name = "tracking_number", length = 100)
    private String trackingNumber;

    @Column(name = "paid_at")
    private LocalDateTime paidAt;

    @Column(name = "shipped_at")
    private LocalDateTime shippedAt;

    @Column(name = "delivered_at")
    private LocalDateTime deliveredAt;


    @Column(name="created_at",nullable = false, updatable = false)
    private LocalDateTime createdAT = LocalDateTime.now();

    @Column(name="updated_at",nullable = false)
    private LocalDateTime updateAT = LocalDateTime.now();


    // excluido de toString/equals/hashCode: OrderHasProduct apunta de vuelta a Order y Lombok entraría en recursión infinita
    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<OrderHasProduct> orderHasProducts = new ArrayList<>();

    // intentos de pago de Mercado Pago (rechazados y el aprobado): son los comprobantes
    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL)
    @OrderBy("createdAT DESC")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<OrderPayment> payments = new ArrayList<>();

    public boolean isPickup() {
        return "RECOGIDA".equals(deliveryMethod);
    }

    @PreUpdate
    public void onUpdate(){
        this.updateAT = LocalDateTime.now();
    }
}
