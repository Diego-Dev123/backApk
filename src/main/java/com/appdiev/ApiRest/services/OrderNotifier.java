package com.appdiev.ApiRest.services;

import com.appdiev.ApiRest.models.Order;
import com.appdiev.ApiRest.models.OrderHasProduct;
import com.appdiev.ApiRest.repositories.UserRepository;
import org.springframework.stereotype.Component;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

// textos de las notificaciones de pedidos; "audience" le dice a la app qué pantalla abrir
@Component
public class OrderNotifier {

    private final PushNotificationService push;
    private final UserRepository userRepository;

    public OrderNotifier(PushNotificationService push, UserRepository userRepository) {
        this.push = push;
        this.userRepository = userRepository;
    }

    // pago aprobado: aviso a todos los admin y al cliente
    public void paid(Order order) {
        String products = order.getOrderHasProducts().stream()
                .map(this::itemText)
                .collect(Collectors.joining(", "));
        List<String> adminTokens = userRepository.findNotificationTokensByRole("ADMIN");
        push.send(adminTokens,
                "¡Te pagaron! Pedido #" + order.getId(),
                products + " · " + money(order.getTotal()),
                data(order, "admin", "ORDER_PAID"));

        push.send(List.of(nullSafe(order.getUser().getNotificationToken())),
                "Pago confirmado",
                "Tu pedido #" + order.getId() + " ya se está empacando",
                data(order, "client", "ORDER_PAID"));
    }

    public void shipped(Order order) {
        push.send(List.of(nullSafe(order.getUser().getNotificationToken())),
                "Tu pedido va en camino",
                "Pedido #" + order.getId() + " enviado por " + order.getCarrier() + ", guía " + order.getTrackingNumber(),
                data(order, "client", "ORDER_SHIPPED"));
    }

    public void delivered(Order order) {
        push.send(List.of(nullSafe(order.getUser().getNotificationToken())),
                "Pedido entregado",
                "Tu pedido #" + order.getId() + " fue entregado. ¿Qué tal te pareció? Califica tus productos",
                data(order, "client", "ORDER_DELIVERED"));
    }

    public void readyForPickup(Order order) {
        String where = order.getPickupPoint() != null ? " en " + order.getPickupPoint().getName() : "";
        push.send(List.of(nullSafe(order.getUser().getNotificationToken())),
                "¡Tu pedido está listo!",
                "Recoge el pedido #" + order.getId() + where + ". Muestra tu código " + order.getPickupCode(),
                data(order, "client", "ORDER_READY_PICKUP"));
    }

    // stock bajo tras una venta: solo admins
    public void lowStock(com.appdiev.ApiRest.models.Product product) {
        Integer left = product.available();
        push.send(userRepository.findNotificationTokensByRole("ADMIN"),
                left != null && left <= 0 ? "Producto agotado" : "Stock bajo",
                product.getName() + (left != null && left <= 0 ? " se agotó" : ": quedan " + left + " unidades"),
                Map.of("type", "LOW_STOCK", "product_id", String.valueOf(product.getId()), "audience", "admin"));
    }

    private Map<String, String> data(Order order, String audience, String type) {
        return Map.of(
                "type", type,
                "order_id", String.valueOf(order.getId()),
                "audience", audience
        );
    }

    private String itemText(OrderHasProduct item) {
        return item.getProduct().getName() + " x" + item.getQuantity();
    }

    private String money(java.math.BigDecimal value) {
        NumberFormat format = NumberFormat.getNumberInstance(Locale.forLanguageTag("es-CO"));
        format.setMaximumFractionDigits(0);
        return "$ " + format.format(value == null ? 0 : value);
    }

    private String nullSafe(String token) {
        return token == null ? "" : token;
    }
}
