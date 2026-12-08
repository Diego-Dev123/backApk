package com.appdiev.ApiRest.services;

import com.appdiev.ApiRest.models.CartItem;
import com.appdiev.ApiRest.models.Product;
import com.appdiev.ApiRest.repositories.CartItemRepository;
import com.appdiev.ApiRest.repositories.ProductRepository;
import com.appdiev.ApiRest.services.pricing.PricingService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// carrito del usuario del token. Los precios se leen de la BD en cada consulta (precio + IVA de hoy)
@Service
@RequiredArgsConstructor
public class CartService {

    private static final int MAX_QUANTITY = 99;

    private final CartItemRepository cartRepository;
    private final ProductRepository productRepository;
    private final OrderService orderService;
    private final StoreSettingsService settingsService;

    @Transactional(readOnly = true)
    public List<Map<String, Object>> mine() {
        Long me = orderService.currentUser().getId();
        BigDecimal generalRate = settingsService.get().getGeneralTaxRate();
        return cartRepository.findByUser(me).stream()
                .filter(c -> c.getProduct().getDeletedAt() == null)
                .map(c -> toResponse(c, generalRate))
                .toList();
    }

    // fija la cantidad (si no estaba, lo agrega)
    @Transactional
    public List<Map<String, Object>> setQuantity(Long productId, Integer quantity) {
        Long me = orderService.currentUser().getId();
        if (quantity == null || quantity <= 0) {
            cartRepository.deleteOne(me, productId);
            return mine();
        }
        Product product = productRepository.findByIdAndDeletedAtIsNull(productId)
                .orElseThrow(() -> new IllegalArgumentException("El producto ya no está disponible"));
        if ("PROXIMAMENTE".equals(product.phase())) {
            throw new IllegalArgumentException(product.getName() + " todavía no está a la venta");
        }
        CartItem item = cartRepository.findByUserIdAndProductId(me, productId).orElseGet(() -> {
            CartItem c = new CartItem();
            c.setUserId(me);
            c.setProduct(product);
            return c;
        });
        item.setQuantity(Math.min(quantity, MAX_QUANTITY));
        item.setUpdatedAt(LocalDateTime.now());
        cartRepository.save(item);
        return mine();
    }

    @Transactional
    public List<Map<String, Object>> remove(Long productId) {
        cartRepository.deleteOne(orderService.currentUser().getId(), productId);
        return mine();
    }

    @Transactional
    public void clear() {
        cartRepository.deleteAllByUser(orderService.currentUser().getId());
    }

    // lo llama el pago aprobado (puede no haber usuario en el contexto: webhook)
    @Transactional
    public void removePurchased(Long userId, Collection<Long> productIds) {
        if (userId == null || productIds == null || productIds.isEmpty()) return;
        cartRepository.deleteProducts(userId, productIds);
    }

    private Map<String, Object> toResponse(CartItem c, BigDecimal generalRate) {
        Product p = c.getProduct();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", String.valueOf(p.getId()));
        m.put("name", p.getName());
        m.put("price", PricingService.finalPrice(p, generalRate));
        m.put("base_price", p.effectivePrice());
        m.put("tax_rate", PricingService.rateOf(p, generalRate));
        m.put("image1", p.getImage1() == null ? "" : com.appdiev.ApiRest.config.APIConfig.BASE_URL + p.getImage1().replaceFirst("^/+", ""));
        m.put("id_category", p.getCategory() == null ? "" : String.valueOf(p.getCategory().getId()));
        m.put("quantity", c.getQuantity());
        Integer available = p.inPresale() ? p.presaleLeft() : p.available();
        m.put("available", available);
        m.put("stock_status", InventoryService.stockStatus(p));
        return m;
    }
}
