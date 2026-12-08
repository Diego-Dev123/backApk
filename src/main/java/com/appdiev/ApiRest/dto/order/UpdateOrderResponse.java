package com.appdiev.ApiRest.dto.order;

import com.appdiev.ApiRest.dto.address.AddressResponse;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class UpdateOrderResponse {

    private Long id;

    @JsonProperty("id_user")
    private Long idUser;

    private String status;

    private AddressResponse address;

    private List<OrderProductResponse> products;

    @JsonProperty("created_at")
    private LocalDateTime createdAt;
    @JsonProperty("updated_at")
    private LocalDateTime updatedAt;
}
