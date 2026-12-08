package com.appdiev.ApiRest.dto.order;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.List;

// lo que envía la app al pagar o cotizar: dirección, productos y cupón (los precios los pone el backend)
@Data
public class CreateOrderRequest {

    @JsonProperty("id_address")
    private Long idAddress;

    private List<ProductQuantity> products;

    @JsonProperty("coupon_code")
    private String couponCode;
    // ENVIO (por defecto) o RECOGIDA
    @JsonProperty("delivery_method")
    private String deliveryMethod;
    @JsonProperty("id_pickup_point")
    private Long idPickupPoint;

    @Data
    public static class ProductQuantity {
        private Long id;
        private Long quantity;
    }

}
