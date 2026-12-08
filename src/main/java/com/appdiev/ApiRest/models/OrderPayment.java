package com.appdiev.ApiRest.models;

import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.time.LocalDateTime;

// comprobante: copia de un pago de Mercado Pago ligado al pedido
@Entity
@Table(name = "order_payments")
@Data
@NoArgsConstructor
public class OrderPayment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "id_order", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Order order;

    @Column(name = "mp_payment_id", nullable = false, unique = true)
    private Long mpPaymentId;

    // approved, rejected, pending, in_process, refunded...
    @Column(length = 40)
    private String status;

    @Column(name = "status_detail", length = 100)
    private String statusDetail;

    // visa, pse, efecty...
    @Column(name = "payment_method", length = 60)
    private String paymentMethod;

    // credit_card, debit_card, ticket, bank_transfer...
    @Column(name = "payment_type", length = 60)
    private String paymentType;

    private Integer installments;

    @Column(name = "last_four_digits", length = 4)
    private String lastFourDigits;

    private Double amount;

    @Column(length = 5)
    private String currency;

    @Column(name = "payer_email", length = 255)
    private String payerEmail;

    @Column(name = "date_approved")
    private LocalDateTime dateApproved;

    // false = pago de prueba (sandbox de Mercado Pago)
    @Column(name = "live_mode", columnDefinition = "BIT(1) NOT NULL DEFAULT 1")
    private boolean liveMode = true;

    @Column(name = "amount_refunded")
    private Double amountRefunded;

    @Column(name="created_at",nullable = false, updatable = false)
    private LocalDateTime createdAT = LocalDateTime.now();

    @Column(name="updated_at",nullable = false)
    private LocalDateTime updateAT = LocalDateTime.now();

    @PreUpdate
    public void onUpdate(){
        this.updateAT = LocalDateTime.now();
    }
}
