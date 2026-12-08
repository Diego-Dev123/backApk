package com.appdiev.ApiRest.services;

import com.appdiev.ApiRest.dto.inventory.AdjustStockRequest;
import com.appdiev.ApiRest.dto.inventory.InventoryItemResponse;
import com.appdiev.ApiRest.dto.inventory.MovementResponse;
import com.appdiev.ApiRest.models.*;
import com.appdiev.ApiRest.repositories.InventoryMovementRepository;
import com.appdiev.ApiRest.repositories.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

// stock = unidades en bodega; reserved = apartadas por pedidos sin pagar; disponible = stock - reserved
@Service
@RequiredArgsConstructor
public class InventoryService {

    public static final String RESERVED = "RESERVED", COMMITTED = "COMMITTED", RELEASED = "RELEASED";

    private final ProductRepository productRepository;
    private final InventoryMovementRepository movementRepository;
    private final OrderNotifier notifier;
    private final AuditService audit;
    private final org.springframework.context.ApplicationEventPublisher events;

    // un producto pasó de agotado a disponible: lo escucha el aviso de "volvió"
    public record BackInStock(Long productId) {
    }

    private void backInStockIf(int availableBefore, Product p) {
        if (p.tracksStock() && availableBefore <= 0 && p.available() > 0) events.publishEvent(new BackInStock(p.getId()));
    }

    // dentro de la transacción del checkout; products ya bloqueados (lockAllByIds)
    public void reserve(Order order, Map<Long, Long> quantities, List<Product> lockedProducts) {
        for (Product p : lockedProducts) {
            int q = Math.toIntExact(quantities.get(p.getId()));
            if (p.inPresale()) {
                Integer left = p.presaleLeft();
                if (left != null && left < q) {
                    throw new com.appdiev.ApiRest.exceptions.ConflictException(left == 0
                            ? "Se agotaron los cupos de preventa de " + p.getName()
                            : "Solo quedan " + left + " cupos de preventa de " + p.getName());
                }
                p.setPresaleTaken(p.getPresaleTaken() + q);
                continue;
            }
            if (!p.tracksStock()) continue;
            if (p.available() < q) {
                throw new com.appdiev.ApiRest.exceptions.ConflictException(p.available() == 0
                        ? p.getName() + " está agotado"
                        : "Solo quedan " + p.available() + " unidades de " + p.getName());
            }
            p.setReserved(p.getReserved() + q);
            log(p, "RESERVA", q, "Pedido pendiente de pago", order.getId(), null);
        }
        order.setStockState(RESERVED);
    }

    // pago aprobado: lo reservado pasa a vendido
    @Transactional
    @org.springframework.cache.annotation.CacheEvict(cacheNames = com.appdiev.ApiRest.config.CacheConfig.CATALOG, allEntries = true)
    public void commit(Order order) {
        if (COMMITTED.equals(order.getStockState())) return;
        boolean wasReserved = RESERVED.equals(order.getStockState());
        List<Product> locked = lock(order);
        List<Product> low = new ArrayList<>();
        for (Product p : locked) {
            int q = quantityOf(order, p);
            p.setSold(p.getSold() + q);
            // preventa: el cupo ya se apartó; la bodega no se toca hasta que llegue la mercancía
            if (!p.tracksStock() || isPresaleLine(order, p)) continue;
            if (wasReserved) p.setReserved(Math.max(0, p.getReserved() - q));
            // pago tardío tras liberar: se descuenta igual (puede quedar en 0 y avisa al admin)
            p.setStock(Math.max(0, p.getStock() - q));
            log(p, "VENTA", -q, "Pedido pagado", order.getId(), null);
            if (p.available() <= p.getLowStockThreshold()) low.add(p);
        }
        order.setStockState(COMMITTED);
        low.forEach(notifier::lowStock);
    }

    // pedido vencido o cancelado sin pagar
    @Transactional
    @org.springframework.cache.annotation.CacheEvict(cacheNames = com.appdiev.ApiRest.config.CacheConfig.CATALOG, allEntries = true)
    public void release(Order order) {
        if (!RESERVED.equals(order.getStockState())) return;
        for (Product p : lock(order)) {
            int q = quantityOf(order, p);
            if (isPresaleLine(order, p)) {
                p.setPresaleTaken(Math.max(0, p.getPresaleTaken() - q));
                continue;
            }
            if (!p.tracksStock()) continue;
            int before = p.available();
            p.setReserved(Math.max(0, p.getReserved() - q));
            log(p, "LIBERACION", -q, "Reserva vencida", order.getId(), null);
            backInStockIf(before, p);
        }
        order.setStockState(RELEASED);
    }

    // devolución aprobada: vuelve a bodega
    @Transactional
    @org.springframework.cache.annotation.CacheEvict(cacheNames = com.appdiev.ApiRest.config.CacheConfig.CATALOG, allEntries = true)
    public void restock(Product product, int quantity, Long orderId, Long userId) {
        Product p = productRepository.lockAllByIds(List.of(product.getId())).get(0);
        int before = p.available() == null ? 0 : p.available();
        p.setSold(Math.max(0, p.getSold() - quantity));
        if (p.tracksStock()) p.setStock(p.getStock() + quantity);
        backInStockIf(before, p);
        log(p, "DEVOLUCION", quantity, "Devolución aprobada", orderId, userId);
    }

    // solo ADMIN: ENTRADA suma, AJUSTE fija el conteo físico
    @Transactional
    @org.springframework.cache.annotation.CacheEvict(cacheNames = com.appdiev.ApiRest.config.CacheConfig.CATALOG, allEntries = true)
    public InventoryItemResponse adjust(Long productId, AdjustStockRequest request, Long userId) {
        Product p = productRepository.lockAllByIds(List.of(productId)).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("El producto no existe"));
        if (request.getQuantity() == null) throw new IllegalArgumentException("La cantidad es obligatoria");
        String type = request.getType() == null ? "" : request.getType().toUpperCase();
        int current = p.getStock() == null ? 0 : p.getStock();
        int availableBefore = p.available() == null ? 0 : p.available();
        int next;
        switch (type) {
            case "ENTRADA" -> {
                if (request.getQuantity() <= 0) throw new IllegalArgumentException("La entrada debe ser mayor a 0");
                next = current + request.getQuantity();
            }
            case "AJUSTE" -> {
                if (request.getQuantity() < 0) throw new IllegalArgumentException("El conteo no puede ser negativo");
                if (request.getQuantity() < p.getReserved()) {
                    throw new IllegalArgumentException("Hay " + p.getReserved() + " unidades apartadas en pedidos sin pagar");
                }
                next = request.getQuantity();
            }
            default -> throw new IllegalArgumentException("Tipo no válido (ENTRADA o AJUSTE)");
        }
        if (next > 1_000_000) throw new IllegalArgumentException("Cantidad no válida");
        audit.record("STOCK", "PRODUCT", p.getId(),
                java.util.Map.of("stock", current, "low_stock_threshold", p.getLowStockThreshold()),
                java.util.Map.of("stock", next, "low_stock_threshold",
                        request.getLowStockThreshold() != null ? request.getLowStockThreshold() : p.getLowStockThreshold()));
        p.setStock(next);
        if (request.getLowStockThreshold() != null) {
            if (request.getLowStockThreshold() < 0) throw new IllegalArgumentException("Umbral no válido");
            p.setLowStockThreshold(request.getLowStockThreshold());
        }
        String reason = request.getReason() == null || request.getReason().isBlank() ? type : request.getReason().trim();
        log(p, type, next - current, reason.length() > 255 ? reason.substring(0, 255) : reason, null, userId);
        Product saved = productRepository.save(p);
        backInStockIf(availableBefore, saved);
        return toItem(saved);
    }

    @Transactional(readOnly = true)
    public List<InventoryItemResponse> list(boolean onlyLow) {
        return productRepository.findByDeletedAtIsNullOrderByNameAsc().stream()
                .filter(p -> !onlyLow || isLow(p))
                .map(this::toItem)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MovementResponse> movements(Long productId) {
        return movementRepository.findByProductIdOrderByCreatedAtDesc(productId, PageRequest.of(0, 100)).stream()
                .map(m -> new MovementResponse(m.getId(), m.getType(), m.getQuantity(), m.getStockAfter(),
                        m.getReservedAfter(), m.getReason(), m.getOrderId(), m.getCreatedAt()))
                .toList();
    }

    public static boolean isLow(Product p) {
        return p.tracksStock() && p.available() <= p.getLowStockThreshold();
    }

    public static String stockStatus(Product p) {
        if (!p.tracksStock()) return "DISPONIBLE";
        if (p.available() <= 0) return "AGOTADO";
        if (p.available() <= p.getLowStockThreshold()) return "ULTIMAS_UNIDADES";
        return "DISPONIBLE";
    }

    public InventoryItemResponse toItem(Product p) {
        return new InventoryItemResponse(p.getId(), p.getName(), com.appdiev.ApiRest.utils.ImageStorage.publicUrl(p.getImage1()), p.getStock(), p.getReserved(),
                p.available(), p.getSold(), p.getLowStockThreshold(), stockStatus(p), isLow(p));
    }

    private List<Product> lock(Order order) {
        List<Long> ids = order.getOrderHasProducts().stream().map(i -> i.getProduct().getId()).toList();
        return ids.isEmpty() ? List.of() : productRepository.lockAllByIds(ids);
    }

    private static boolean isPresaleLine(Order order, Product p) {
        return order.getOrderHasProducts().stream().anyMatch(i -> i.getProduct().getId().equals(p.getId()) && i.isPresale());
    }

    private int quantityOf(Order order, Product p) {
        return order.getOrderHasProducts().stream()
                .filter(i -> i.getProduct().getId().equals(p.getId()))
                .mapToInt(i -> Math.toIntExact(i.getQuantity()))
                .sum();
    }

    private void log(Product p, String type, int quantity, String reason, Long orderId, Long userId) {
        InventoryMovement m = new InventoryMovement();
        m.setProduct(p);
        m.setType(type);
        m.setQuantity(quantity);
        m.setStockAfter(p.getStock());
        m.setReservedAfter(p.getReserved());
        m.setReason(reason);
        m.setOrderId(orderId);
        m.setUserId(userId);
        movementRepository.save(m);
    }
}
