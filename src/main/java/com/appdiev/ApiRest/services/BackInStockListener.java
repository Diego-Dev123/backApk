package com.appdiev.ApiRest.services;

import com.appdiev.ApiRest.repositories.ProductRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

// después de confirmar el cambio de stock avisa a los suscritos (si se deshace, no avisa)
@Component
public class BackInStockListener {

    private final EngagementService engagement;
    private final ProductRepository products;

    public BackInStockListener(EngagementService engagement, ProductRepository products) {
        this.engagement = engagement;
        this.products = products;
    }

    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void on(InventoryService.BackInStock event) {
        products.findById(event.productId()).ifPresent(engagement::notifyBackInStock);
    }
}
