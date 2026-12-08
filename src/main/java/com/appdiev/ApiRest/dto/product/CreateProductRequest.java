package com.appdiev.ApiRest.dto.product;


import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import org.springframework.web.multipart.MultipartFile;

@Data
public class CreateProductRequest {

    private Long id_category;
    private String name;
    private String description;
    private Double price;
    // opcionales: costo, IVA propio (vacío = general) y stock inicial (solo al crear)
    private Double cost_price;
    private Double tax_rate;
    private Integer stock;
    private Integer low_stock_threshold;
    private MultipartFile[] files;
}
