package com.appdiev.ApiRest.dto.order;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class OrderPaymentResponse {

    @JsonProperty("mp_payment_id")
    private Long mpPaymentId;

    private String status;

    @JsonProperty("status_detail")
    private String statusDetail;

    @JsonProperty("payment_method")
    private String paymentMethod;

    @JsonProperty("payment_type")
    private String paymentType;

    private Integer installments;

    @JsonProperty("last_four_digits")
    private String lastFourDigits;

    private Double amount;

    private String currency;

    @JsonProperty("payer_email")
    private String payerEmail;

    @JsonProperty("date_approved")
    private LocalDateTime dateApproved;
    // false = transacción de prueba
    @JsonProperty("live_mode")
    private boolean liveMode = true;
    @JsonProperty("amount_refunded")
    private Double amountRefunded;

    @JsonProperty("created_at")
    private LocalDateTime createdAt;
}
