package com.appdiev.ApiRest.dto.order;

import java.math.BigDecimal;

import com.appdiev.ApiRest.dto.address.AddressResponse;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class OrderResponse {

    private Long id;

    @JsonProperty("id_user")
    private Long idUser;

    private String status;

    private BigDecimal total;

    private BigDecimal subtotal;

    @JsonProperty("tax_total")
    private BigDecimal taxTotal;

    @JsonProperty("discount_total")
    private BigDecimal discountTotal;

    @JsonProperty("coupon_code")
    private String couponCode;

    // fin de la reserva de stock (pedido sin pagar)
    @JsonProperty("reserved_until")
    private LocalDateTime reservedUntil;

    private String carrier;

    @JsonProperty("tracking_number")
    private String trackingNumber;

    // enlace para pagar un pedido que quedó sin pagar
    @JsonProperty("payment_url")
    private String paymentUrl;

    private AddressResponse address;
    @JsonProperty("delivery_method")
    private String deliveryMethod;
    @JsonProperty("pickup_point")
    private com.appdiev.ApiRest.models.PickupPoint pickupPoint;
    // solo para el dueño del pedido
    @JsonProperty("pickup_code")
    private String pickupCode;
    @JsonProperty("ready_at")
    private LocalDateTime readyAt;
    @JsonProperty("refunded_total")
    private BigDecimal refundedTotal;

    // datos del comprador: el admin los necesita para la guía de envío
    private OrderClientResponse client;

    private List<OrderProductResponse> products;

    // pago aprobado (o el último intento): es el comprobante
    private OrderPaymentResponse payment;

    @JsonProperty("paid_at")
    private LocalDateTime paidAt;
    @JsonProperty("shipped_at")
    private LocalDateTime shippedAt;
    @JsonProperty("delivered_at")
    private LocalDateTime deliveredAt;

    @JsonProperty("created_at")
    private LocalDateTime createdAt;
    @JsonProperty("updated_at")
    private LocalDateTime updatedAt;
}
