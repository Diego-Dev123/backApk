package com.appdiev.ApiRest.dto.order;

import lombok.Data;

@Data
public class OrderClientResponse {
    private Long id;
    private String name;
    private String lastname;
    private String email;
    private String phone;
}
