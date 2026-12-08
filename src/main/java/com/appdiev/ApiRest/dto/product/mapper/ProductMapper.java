package com.appdiev.ApiRest.dto.product.mapper;

import com.appdiev.ApiRest.services.InventoryService;


import com.appdiev.ApiRest.config.APIConfig;
import com.appdiev.ApiRest.dto.product.ProductResponse;
import com.appdiev.ApiRest.models.Product;
import org.springframework.stereotype.Component;

@Component
public class ProductMapper {

    private final com.appdiev.ApiRest.services.StoreSettingsService settingsService;

    public ProductMapper(com.appdiev.ApiRest.services.StoreSettingsService settingsService) {
        this.settingsService = settingsService;
    }


    public ProductResponse toProductResponse(Product product) {
        ProductResponse response = new ProductResponse();
        response.setId(product.getId());
        response.setName(product.getName());
        response.setDescription(product.getDescription());
        response.setPrice(product.getPrice());
        response.setAvailable(product.available());
        response.setPhase(product.phase());
        response.setLaunchAt(product.getLaunchAt());
        response.setPresaleStartAt(product.getPresaleStartAt());
        response.setPresaleEndAt(product.getPresaleEndAt());
        response.setPresalePrice(product.getPresalePrice());
        response.setPresaleLimit(product.getPresaleLimit());
        response.setPresaleLeft(product.presaleLeft());
        response.setPresaleShipsAt(product.getPresaleShipsAt());
        // precio guardado = sin IVA; al cliente se le muestra y cobra con IVA
        java.math.BigDecimal rate = com.appdiev.ApiRest.services.pricing.PricingService.rateOf(product, settingsService.get().getGeneralTaxRate());
        java.math.BigDecimal finalPrice = com.appdiev.ApiRest.services.pricing.PricingService.withTax(product.effectivePrice(), rate);
        response.setEffectivePrice(finalPrice);
        response.setBasePrice(product.effectivePrice());
        response.setTaxAmount(product.effectivePrice() == null ? null : finalPrice.subtract(product.effectivePrice()));
        response.setAppliedTaxRate(rate);
        response.setPriceWithTax(com.appdiev.ApiRest.services.pricing.PricingService.withTax(product.getPrice(), rate));
        response.setStockStatus(InventoryService.stockStatus(product));
        response.setTaxRate(product.getTaxRate());
        response.setStock(product.getStock());
        response.setLowStockThreshold(product.getLowStockThreshold());
        // el costo solo lo ve el admin
        if (isAdmin()) response.setCostPrice(product.getCostPrice());
        response.setCreatedAt(product.getCreatedAT());
        response.setUpdatedAt(product.getUpdateAT());
        response.setIdCategory(product.getCategory().getId());
        if (product.getDeletedAt() != null) {
            response.setDeletedAt(product.getDeletedAt().atZone(java.time.ZoneId.systemDefault()).toOffsetDateTime());
        }

        if (product.getImage1() != null){
            response.setImage1(APIConfig.BASE_URL + product.getImage1().replaceFirst("^/+", ""));
        }

        if (product.getImage2() != null){
            response.setImage2(APIConfig.BASE_URL + product.getImage2().replaceFirst("^/+", ""));
        }

        return response;
    }

    private static boolean isAdmin() {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
