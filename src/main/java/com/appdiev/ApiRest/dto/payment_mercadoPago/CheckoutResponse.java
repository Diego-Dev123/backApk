package com.appdiev.ApiRest.dto.payment_mercadoPago;


import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class CheckoutResponse {
    @JsonProperty("init_point")
    private String initPoint;

    // pedido creado para este pago
    @JsonProperty("id_order")
    private Long idOrder;
}
