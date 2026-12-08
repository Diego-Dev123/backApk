package com.appdiev.ApiRest.services;

import com.appdiev.ApiRest.dto.order.QuoteResponse;
import com.appdiev.ApiRest.models.Coupon;
import com.appdiev.ApiRest.services.pricing.PricingService;
import java.util.Collection;
import java.util.Optional;
import java.util.TreeMap;


import com.appdiev.ApiRest.dto.order.CreateOrderRequest;
import com.appdiev.ApiRest.dto.order.OrderResponse;
import com.appdiev.ApiRest.dto.order.UpdateOrderRequest;
import com.appdiev.ApiRest.dto.order.mapper.OrderMapper;
import com.appdiev.ApiRest.exceptions.ForbiddenException;
import com.appdiev.ApiRest.models.Address;
import com.appdiev.ApiRest.models.Order;
import com.appdiev.ApiRest.models.OrderHasProduct;
import com.appdiev.ApiRest.models.OrderStatus;
import com.appdiev.ApiRest.models.Product;
import com.appdiev.ApiRest.models.User;
import com.appdiev.ApiRest.models.id.OrderHasProductId;
import com.appdiev.ApiRest.repositories.AddressRepository;
import com.appdiev.ApiRest.repositories.OrderRepository;
import com.appdiev.ApiRest.repositories.ProductRepository;
import com.appdiev.ApiRest.repositories.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class OrderService {
    @Autowired
    private OrderRepository orderRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private AddressRepository addressRepository;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private OrderMapper orderMapper;
    @Autowired
    private OrderNotifier orderNotifier;

    @Autowired
    private InventoryService inventoryService;
    @Autowired
    private AuditService audit;
    @Autowired
    private CouponService couponService;
    @Autowired
    private StoreSettingsService settingsService;
    @Autowired
    private com.appdiev.ApiRest.repositories.PickupPointRepository pickupPointRepository;

    private static final java.security.SecureRandom RANDOM = new java.security.SecureRandom();
    // sin caracteres que se confunden (0/O, 1/I)
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    public static String newPickupCode() {
        StringBuilder sb = new StringBuilder(6);
        for (int i = 0; i < 6; i++) sb.append(CODE_CHARS.charAt(RANDOM.nextInt(CODE_CHARS.length())));
        return sb.toString();
    }

    // resumen del carrito con IVA y cupón, sin guardar nada (el error del cupón no bloquea)
    @Transactional(readOnly = true)
    public QuoteResponse quote(CreateOrderRequest request) {
        User current = currentUser();
        Map<Long, Long> quantities = productQuantities(request.getProducts());
        List<Product> products = activeProducts(quantities.keySet());
        Coupon coupon = null;
        String couponError = null;
        String code = CouponService.normalize(request.getCouponCode());
        if (!code.isEmpty()) {
            try {
                coupon = couponService.validate(code, current.getId(), products, quantities, false);
            } catch (IllegalArgumentException e) {
                couponError = e.getMessage();
            }
        }
        PricingService.Quote q = PricingService.quote(products, quantities, settingsService.get().getGeneralTaxRate(), coupon);
        List<QuoteResponse.Line> lines = q.lines().stream().map(l -> new QuoteResponse.Line(
                l.product().getId(), l.product().getName(), l.quantity(), l.unitPrice(), l.taxRate(),
                l.discount(), l.net(), l.product().available())).toList();
        return new QuoteResponse(lines, q.subtotal(), q.taxTotal(), q.discountTotal(), q.total(),
                coupon != null ? coupon.getCode() : null, couponError);
    }

    // pedido sin pagar del usuario del token; precios, IVA, cupón y stock salen de la BD
    @Transactional
    public Order createPending(CreateOrderRequest request){
        User current = currentUser();
        boolean pickup = "RECOGIDA".equalsIgnoreCase(trim(request.getDeliveryMethod()));
        if (!pickup && request.getIdAddress() == null) {
            throw new IllegalArgumentException("La direccion es obligatoria");
        }
        Map<Long, Long> quantities = productQuantities(request.getProducts());
        String code = CouponService.normalize(request.getCouponCode());

        User user = userRepository.findById(current.getId()).orElseThrow(
                () -> new RuntimeException("El usuario no existe")
        );
        Address address = null;
        com.appdiev.ApiRest.models.PickupPoint point = null;
        if (pickup) {
            if (request.getIdPickupPoint() == null) throw new IllegalArgumentException("Elige el punto de recogida");
            point = pickupPointRepository.findById(request.getIdPickupPoint())
                    .filter(com.appdiev.ApiRest.models.PickupPoint::isActive)
                    .orElseThrow(() -> new IllegalArgumentException("El punto de recogida no está disponible"));
        } else {
            address = addressRepository.findById(request.getIdAddress()).orElseThrow(
                    () -> new RuntimeException("La direccion no existe")
            );
            if (!address.getUser().getId().equals(user.getId())) {
                throw new ForbiddenException("Esta direccion no te pertenece");
            }
        }

        // idempotencia: el mismo carrito pendiente y vigente reutiliza su pedido (doble toque, reintento)
        String hash = cartHash(quantities, code, pickup ? "P" + point.getId() : String.valueOf(address.getId()));
        Optional<Order> existing = orderRepository.findFirstByUserIdAndCartHashAndStatusOrderByCreatedATDesc(
                user.getId(), hash, OrderStatus.PENDIENTE_PAGO.name());
        if (existing.isPresent() && existing.get().getReservedUntil() != null
                && existing.get().getReservedUntil().isAfter(LocalDateTime.now().plusMinutes(2))
                && existing.get().getPaymentUrl() != null) {
            return existing.get();
        }

        // bloquea las filas de producto: dos checkouts no pueden apartar la misma unidad
        List<Product> products = productRepository.lockAllByIds(quantities.keySet());
        if (products.size() != quantities.size() || products.stream().anyMatch(p -> p.getDeletedAt() != null)) {
            throw new RuntimeException("Uno de los productos ya no está disponible");
        }
        for (Product p : products) {
            if ("PROXIMAMENTE".equals(p.phase())) {
                throw new IllegalArgumentException(p.getName() + " todavía no está a la venta");
            }
        }
        Coupon coupon = code.isEmpty() ? null : couponService.validate(code, user.getId(), products, quantities, true);
        PricingService.Quote q = PricingService.quote(products, quantities, settingsService.get().getGeneralTaxRate(), coupon);
        if (q.total().signum() <= 0) {
            throw new IllegalArgumentException("El total debe ser mayor a 0");
        }

        Order order = new Order();
        order.setUser(user);
        order.setAddress(address);
        order.setDeliveryMethod(pickup ? "RECOGIDA" : "ENVIO");
        order.setPickupPoint(point);
        order.setStatus(OrderStatus.PENDIENTE_PAGO.name());
        order.setTotal(q.total());
        order.setSubtotal(q.subtotal());
        order.setTaxTotal(q.taxTotal());
        order.setDiscountTotal(q.discountTotal());
        order.setCoupon(coupon);
        order.setCartHash(hash);
        order.setReservedUntil(LocalDateTime.now().plusMinutes(settingsService.get().getReservationMinutes()));
        Order savedOrder = orderRepository.save(order);

        for (PricingService.Line line : q.lines()) {
            Product product = line.product();
            OrderHasProduct orderHasProduct = new OrderHasProduct();
            orderHasProduct.setId(new OrderHasProductId(product.getId(), savedOrder.getId()));
            orderHasProduct.setProduct(product);
            orderHasProduct.setOrder(savedOrder);
            orderHasProduct.setQuantity(line.quantity());
            orderHasProduct.setPrice(line.unitPrice());
            orderHasProduct.setTaxRate(line.taxRate());
            orderHasProduct.setTaxAmount(line.tax());
            orderHasProduct.setDiscount(line.discount());
            orderHasProduct.setUnitCost(product.getCostPrice());
            orderHasProduct.setPresale(product.inPresale());
            // CascadeType.ALL en Order inserta cada fila al confirmar la transacción
            savedOrder.getOrderHasProducts().add(orderHasProduct);
        }
        inventoryService.reserve(savedOrder, quantities, products);
        if (coupon != null) couponService.reserve(coupon, savedOrder, q.discountTotal());
        return savedOrder;
    }

    // tarea programada: pedidos sin pagar vencidos liberan stock y cupón
    @Transactional
    public int expirePending() {
        List<Order> expired = orderRepository.findByStatusAndReservedUntilBefore(
                OrderStatus.PENDIENTE_PAGO.name(), LocalDateTime.now());
        for (Order order : expired) {
            inventoryService.release(order);
            couponService.release(order.getId());
            order.setStatus(OrderStatus.CANCELADO.name());
        }
        return expired.size();
    }

    private List<Product> activeProducts(Collection<Long> ids) {
        return ids.stream()
                .map(id -> productRepository.findByIdAndDeletedAtIsNull(id).orElseThrow(
                        () -> new RuntimeException("El producto " + id + " ya no está disponible")))
                .toList();
    }

    private static String cartHash(Map<Long, Long> quantities, String coupon, String addressId) {
        String raw = new TreeMap<>(quantities) + "|" + coupon + "|" + addressId;
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    // solo ADMIN (SecurityConfig): empacando -> en camino (con guía) -> entregado; avisa al cliente
    @Transactional
    public OrderResponse updateStatus(Long id, UpdateOrderRequest request){
        Order order = orderRepository.findWithDetailById(id).orElseThrow(
                () -> new RuntimeException("La orden no existe")
        );

        OrderStatus next = OrderStatus.from(request.getStatus());
        if (next == null) {
            throw new IllegalArgumentException("Estado no válido");
        }
        String previousStatus = order.getStatus();
        OrderStatus current = OrderStatus.from(order.getStatus());
        if (current == null || !current.canMoveTo(next)) {
            throw new IllegalArgumentException("No se puede pasar de " + order.getStatus() + " a " + next.name());
        }

        if (next == OrderStatus.EN_CAMINO && order.isPickup()) {
            throw new IllegalArgumentException("Este pedido se recoge en tienda: márcalo como listo para recoger");
        }
        if (next == OrderStatus.LISTO_RECOGER && !order.isPickup()) {
            throw new IllegalArgumentException("Este pedido es con envío");
        }
        if (next == OrderStatus.LISTO_RECOGER) {
            order.setReadyAt(LocalDateTime.now());
            if (order.getPickupCode() == null) order.setPickupCode(newPickupCode());
        }
        if (next == OrderStatus.EN_CAMINO) {
            String carrier = trim(request.getCarrier());
            String tracking = trim(request.getTrackingNumber());
            if (carrier.isEmpty() || tracking.isEmpty()) {
                throw new IllegalArgumentException("La transportadora y el número de guía son obligatorios");
            }
            if (carrier.length() > 100 || tracking.length() > 100) {
                throw new IllegalArgumentException("Transportadora o guía demasiado largas");
            }
            order.setCarrier(carrier);
            order.setTrackingNumber(tracking);
            order.setShippedAt(LocalDateTime.now());
        } else if (next == OrderStatus.ENTREGADO) {
            order.setDeliveredAt(LocalDateTime.now());
        }
        order.setStatus(next.name());

        // saveAndFlush ejecuta @PreUpdate ya, para que la respuesta lleve el updated_at nuevo
        Order updatedOrder = orderRepository.saveAndFlush(order);
        audit.record("STATUS", "ORDER", id,
                java.util.Map.of("status", previousStatus),
                java.util.Map.of("status", next.name(), "carrier", String.valueOf(order.getCarrier()),
                        "tracking_number", String.valueOf(order.getTrackingNumber())));
        if (next == OrderStatus.EN_CAMINO) orderNotifier.shipped(updatedOrder);
        if (next == OrderStatus.ENTREGADO) orderNotifier.delivered(updatedOrder);
        if (next == OrderStatus.LISTO_RECOGER) orderNotifier.readyForPickup(updatedOrder);
        return orderMapper.toOrderResponse(updatedOrder);
    }

    // el admin confirma la recogida con el código o el QR ("DIEVAPP:PICKUP:<pedido>:<código>")
    @Transactional
    public OrderResponse confirmPickup(String payload, Long orderIdParam, String codeParam) {
        Long orderId = orderIdParam;
        String code = codeParam;
        if (payload != null && payload.startsWith("DIEVAPP:PICKUP:")) {
            String[] parts = payload.split(":");
            if (parts.length != 4) throw new IllegalArgumentException("Código QR no válido");
            try {
                orderId = Long.parseLong(parts[2]);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Código QR no válido");
            }
            code = parts[3];
        }
        if (orderId == null || code == null || code.isBlank()) throw new IllegalArgumentException("Escribe el pedido y el código");
        Order order = orderRepository.findWithDetailById(orderId)
                .orElseThrow(() -> new IllegalArgumentException("El pedido no existe"));
        if (!order.isPickup()) throw new IllegalArgumentException("El pedido no es de recogida en tienda");
        if (!OrderStatus.LISTO_RECOGER.name().equals(order.getStatus())) {
            throw new IllegalArgumentException(OrderStatus.ENTREGADO.name().equals(order.getStatus())
                    ? "Este pedido ya fue entregado" : "El pedido aún no está listo para recoger");
        }
        // comparación en tiempo constante
        if (order.getPickupCode() == null || !java.security.MessageDigest.isEqual(
                order.getPickupCode().getBytes(java.nio.charset.StandardCharsets.UTF_8),
                code.trim().toUpperCase().getBytes(java.nio.charset.StandardCharsets.UTF_8))) {
            audit.record("PICKUP_FAIL", "ORDER", order.getId(), null, java.util.Map.of("reason", "codigo incorrecto"));
            throw new IllegalArgumentException("El código no coincide");
        }
        order.setStatus(OrderStatus.ENTREGADO.name());
        order.setDeliveredAt(LocalDateTime.now());
        Order saved = orderRepository.saveAndFlush(order);
        audit.record("PICKUP", "ORDER", order.getId(), java.util.Map.of("status", OrderStatus.LISTO_RECOGER.name()),
                java.util.Map.of("status", OrderStatus.ENTREGADO.name()));
        orderNotifier.delivered(saved);
        return orderMapper.toOrderResponse(saved);
    }

    // volver a comprar: productos del pedido con precio y stock de hoy (no crea nada)
    @Transactional(readOnly = true)
    public List<java.util.Map<String, Object>> reorder(Long id) {
        Order order = orderRepository.findWithDetailById(id).orElseThrow(
                () -> new RuntimeException("La orden no existe"));
        if (!order.getUser().getId().equals(currentUser().getId())) {
            throw new ForbiddenException("Este pedido no te pertenece");
        }
        return order.getOrderHasProducts().stream().map(item -> {
            Product p = item.getProduct();
            long wanted = item.getQuantity();
            boolean deleted = p.getDeletedAt() != null || (p.getCategory() != null && p.getCategory().getDeletedAt() != null);
            String phase = p.phase();
            Integer available = p.inPresale() ? p.presaleLeft() : p.available();
            long qty = deleted || "PROXIMAMENTE".equals(phase) ? 0
                    : available == null ? wanted : Math.min(wanted, Math.max(0, available));
            java.math.BigDecimal oldPrice = item.getPrice() != null ? item.getPrice() : p.getPrice();
            java.math.BigDecimal nowPrice = com.appdiev.ApiRest.services.pricing.PricingService.finalPrice(p, settingsService.get().getGeneralTaxRate());
            String state;
            if (qty == 0) state = "NO_DISPONIBLE";
            else if (qty < wanted) state = "CANTIDAD_LIMITADA";
            else if (nowPrice.compareTo(oldPrice) != 0) state = "PRECIO_CAMBIO";
            else state = "OK";
            java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("product", productMapper().toProductResponse(p));
            m.put("requested_quantity", wanted);
            m.put("quantity", qty);
            m.put("old_price", oldPrice);
            m.put("price", nowPrice);
            m.put("state", state);
            return m;
        }).toList();
    }

    @Autowired
    private com.appdiev.ApiRest.dto.product.mapper.ProductMapper productMapper;

    private com.appdiev.ApiRest.dto.product.mapper.ProductMapper productMapper() {
        return productMapper;
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> findByUserId(Long idUser){
        User current = currentUser();
        if (!current.getId().equals(idUser) && !isAdmin()) {
            throw new ForbiddenException("No puedes ver los pedidos de otro usuario");
        }
        List<Order> orders = orderRepository.findByUserIdOrderByCreatedATDesc(idUser);

        return orders.stream().map(o -> withoutCodeIfNotOwner(orderMapper.toOrderResponse(o), o)).collect(Collectors.toList());
    }

    // el código de recogida solo lo ve el cliente (el admin debe pedírselo)
    private OrderResponse withoutCodeIfNotOwner(OrderResponse r, Order o) {
        if (!o.getUser().getId().equals(currentUser().getId())) r.setPickupCode(null);
        return r;
    }

    // el dueño o un ADMIN
    @Transactional(readOnly = true)
    public OrderResponse findById(Long id){
        Order order = orderRepository.findWithDetailById(id).orElseThrow(
                () -> new RuntimeException("La orden no existe")
        );
        checkOwnerOrAdmin(order);
        return withoutCodeIfNotOwner(orderMapper.toOrderResponse(order), order);
    }

    // solo ADMIN: la ruta GET /orders está restringida en SecurityConfig; status admite varios separados por coma
    @Transactional(readOnly = true)
    public List<OrderResponse> findAll(String status){
        List<Order> orders;
        if (status == null || status.isBlank()) {
            orders = orderRepository.findAllByOrderByCreatedATDesc();
        } else {
            List<String> statuses = Arrays.stream(status.split(","))
                    .map(String::trim).map(String::toUpperCase).filter(s -> !s.isEmpty()).toList();
            orders = orderRepository.findByStatusInOrderByCreatedATDesc(statuses);
        }
        return orders.stream().map(o -> withoutCodeIfNotOwner(orderMapper.toOrderResponse(o), o)).collect(Collectors.toList());
    }

    public void checkOwnerOrAdmin(Order order) {
        if (!order.getUser().getId().equals(currentUser().getId()) && !isAdmin()) {
            throw new ForbiddenException("Este pedido no te pertenece");
        }
    }

    // Valida la lista de productos y agrupa los repetidos: la clave primaria es (id_order, id_product)
    private Map<Long, Long> productQuantities(List<CreateOrderRequest.ProductQuantity> items) {
        if (items == null || items.isEmpty()) {
            throw new IllegalArgumentException("Debes enviar al menos 1 producto");
        }
        Map<Long, Long> quantities = new LinkedHashMap<>();
        for (CreateOrderRequest.ProductQuantity item : items) {
            if (item == null || item.getId() == null) {
                throw new IllegalArgumentException("Cada producto debe tener id");
            }
            if (item.getQuantity() == null || item.getQuantity() <= 0) {
                throw new IllegalArgumentException("La cantidad de cada producto debe ser mayor a 0");
            }
            if (item.getQuantity() > 1000) {
                throw new IllegalArgumentException("Cantidad no válida");
            }
            quantities.merge(item.getId(), item.getQuantity(), Long::sum);
        }
        return quantities;
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }

    public User currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof User user)) {
            throw new ForbiddenException("Sesión no válida");
        }
        return user;
    }

    private boolean isAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }
}
