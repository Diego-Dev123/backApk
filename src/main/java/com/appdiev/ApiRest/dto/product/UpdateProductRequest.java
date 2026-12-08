package com.appdiev.ApiRest.dto.product;


import lombok.Data;
import org.springframework.web.multipart.MultipartFile;

@Data
public class UpdateProductRequest {
    private String name;
    private String description;
    private Double price;
    // opcionales: costo, IVA propio (vacío = general) y stock inicial (solo al crear)
    private Double cost_price;
    private Double tax_rate;
    private MultipartFile[] files;
    private Integer[] imageToUpdate;
}
