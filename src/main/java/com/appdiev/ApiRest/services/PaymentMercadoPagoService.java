package com.appdiev.ApiRest.services;

import com.appdiev.ApiRest.config.MercadoPagoProperties;
import com.appdiev.ApiRest.dto.order.CreateOrderRequest;
import com.appdiev.ApiRest.dto.order.OrderResponse;
import com.appdiev.ApiRest.dto.payment_mercadoPago.CheckoutResponse;
import com.appdiev.ApiRest.models.Order;
import com.appdiev.ApiRest.models.OrderPayment;
import com.appdiev.ApiRest.models.OrderStatus;
import com.appdiev.ApiRest.repositories.OrderPaymentRepository;
import com.appdiev.ApiRest.repositories.OrderRepository;
import com.mercadopago.client.payment.PaymentClient;
import com.mercadopago.client.preference.PreferenceBackUrlsRequest;
import com.mercadopago.client.preference.PreferenceClient;
import com.mercadopago.client.preference.PreferenceItemRequest;
import com.mercadopago.client.preference.PreferenceRequest;
import com.mercadopago.core.MPRequestOptions;
import com.mercadopago.exceptions.MPApiException;
import com.mercadopago.net.MPResultsResourcesPage;
import com.mercadopago.net.MPSearchRequest;
import com.mercadopago.resources.payment.Payment;
import com.mercadopago.resources.preference.Preference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

@Service
public class PaymentMercadoPagoService {

    private static final Logger log = LoggerFactory.getLogger(PaymentMercadoPagoService.class);

    // paquete de la app Android: la página de retorno la abre con un intent
    private static final String APP_PACKAGE = "com.dogo.klotinecommercemvvm";
    private static final String APP_SCHEME = "dievapp";

    private final MercadoPagoProperties props;
    private final OrderService orderService;
    private final OrderRepository orderRepository;
    private final OrderPaymentRepository paymentRepository;
    private final OrderNotifier notifier;
    private final TransactionTemplate tx;
    private final InventoryService inventoryService;
    private final CouponService couponService;
    // pago aprobado: lo comprado sale del carrito del cliente (el carrito vive en la BD)
    @org.springframework.beans.factory.annotation.Autowired
    private com.appdiev.ApiRest.repositories.CartItemRepository cartRepository;

    // webhook y retorno pueden llegar a la vez con el mismo pago: se aplican de a uno
    private final Object lock = new Object();

    public PaymentMercadoPagoService(
            MercadoPagoProperties props,
            OrderService orderService,
            OrderRepository orderRepository,
            OrderPaymentRepository paymentRepository,
            OrderNotifier notifier,
            PlatformTransactionManager transactionManager,
            InventoryService inventoryService,
            CouponService couponService) {
        this.inventoryService = inventoryService;
        this.couponService = couponService;
        this.props = props;
        this.orderService = orderService;
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.notifier = notifier;
        this.tx = new TransactionTemplate(transactionManager);
    }

    // crea el pedido (sin pagar) con lo que el usuario eligió y su preferencia de pago
    @Transactional
    public CheckoutResponse createCheckout(CreateOrderRequest request) {
        if (!props.isConfigured()) {
            throw new IllegalStateException("Mercado Pago no está configurado en el servidor");
        }
        Order order = orderService.createPending(request);
        // mismo carrito pendiente: se reutiliza su enlace (no se crea otro cobro)
        if (order.getPaymentUrl() != null) {
            return new CheckoutResponse(order.getPaymentUrl(), order.getId());
        }

        // con descuento se cobra un solo ítem por el total (MP no admite líneas negativas)
        List<PreferenceItemRequest> items = order.getDiscountTotal() != null && order.getDiscountTotal().signum() > 0
                ? List.of(PreferenceItemRequest.builder()
                        .id("ORDER-" + order.getId())
                        .title("Pedido #" + order.getId() + " (con cupón)")
                        .quantity(1)
                        .currencyId("COP")
                        .unitPrice(order.getTotal())
                        .build())
                : order.getOrderHasProducts().stream()
                .map(item -> PreferenceItemRequest.builder()
                        .id(String.valueOf(item.getProduct().getId()))
                        .title(item.getProduct().getName())
                        .quantity(item.getQuantity().intValue())
                        .currencyId("COP")
                        .unitPrice(item.getPrice())
                        .build())
                .toList();

        String base = props.publicUrl();
        PreferenceBackUrlsRequest backUrls = PreferenceBackUrlsRequest.builder()
                .success(base + "/payment/return/success")
                .failure(base + "/payment/return/failure")
                .pending(base + "/payment/return/pending")
                .build();

        PreferenceRequest preferenceRequest = PreferenceRequest.builder()
                .items(items)
                .backUrls(backUrls)
                .autoReturn("approved")
                // así el webhook sabe a qué pedido pertenece el pago
                .externalReference(String.valueOf(order.getId()))
                .notificationUrl(base + "/payment/webhook")
                .statementDescriptor("DIEVAPP")
                // el link deja de servir cuando vence la reserva de stock
                .expires(true)
                .expirationDateTo(order.getReservedUntil().atZone(ZoneId.systemDefault()).toOffsetDateTime())
                .build();

        try {
            Preference preference = new PreferenceClient().create(preferenceRequest, options());
            order.setPreferenceId(preference.getId());
            order.setPaymentUrl(preference.getInitPoint());
            return new CheckoutResponse(preference.getInitPoint(), order.getId());
        } catch (MPApiException e) {
            // lanza RuntimeException: se deshace el pedido
            throw new RuntimeException("No se pudo generar la preferencia de pago: " + e.getApiResponse().getContent());
        } catch (Exception e) {
            throw new RuntimeException("No se pudo generar la preferencia de pago: " + e.getMessage());
        }
    }

    // webhook de Mercado Pago: formato nuevo (type + data.id) y viejo (topic + id)
    public void handleWebhook(Map<String, String> params, Map<String, Object> body) {
        String type = firstNonBlank(params.get("type"), params.get("topic"), body == null ? null : str(body.get("type")));
        if (!"payment".equals(type)) return;

        String id = firstNonBlank(params.get("data.id"), params.get("id"));
        if (id == null && body != null && body.get("data") instanceof Map<?, ?> data) {
            id = str(data.get("id"));
        }
        Long paymentId = parseLong(id);
        if (paymentId != null) syncPayment(paymentId);
    }

    // consulta el pago a Mercado Pago (nunca se confía en lo que llega por la URL) y actualiza el pedido
    public void syncPayment(Long mpPaymentId) {
        try {
            Payment payment = new PaymentClient().get(mpPaymentId, options());
            synchronized (lock) {
                tx.executeWithoutResult(status -> apply(payment));
            }
        } catch (Exception e) {
            log.warn("No se pudo consultar el pago {}: {}", mpPaymentId, e.getMessage());
        }
    }

    // la app la llama al volver del checkout: busca los pagos del pedido por si el webhook no llegó
    public OrderResponse syncOrder(Long orderId) {
        // valida dueño o admin antes de consultar
        orderService.findById(orderId);
        try {
            MPSearchRequest search = MPSearchRequest.builder()
                    .limit(10)
                    .offset(0)
                    .filters(Map.of(
                            "external_reference", String.valueOf(orderId),
                            "sort", "date_created",
                            "criteria", "desc"))
                    .build();
            MPResultsResourcesPage<Payment> page = new PaymentClient().search(search, options());
            if (page != null && page.getResults() != null) {
                synchronized (lock) {
                    for (Payment payment : page.getResults()) {
                        tx.executeWithoutResult(status -> apply(payment));
                    }
                }
            }
        } catch (Exception e) {
            log.warn("No se pudieron buscar los pagos del pedido {}: {}", orderId, e.getMessage());
        }
        return orderService.findById(orderId);
    }

    // guarda el comprobante y, si quedó aprobado, pasa el pedido a EMPACANDO y avisa
    private void apply(Payment payment) {
        Long orderId = parseLong(payment.getExternalReference());
        if (orderId == null) return;
        Order order = orderRepository.findWithDetailById(orderId).orElse(null);
        if (order == null) return;

        OrderPayment record = paymentRepository.findByMpPaymentId(payment.getId()).orElseGet(() -> {
            OrderPayment created = new OrderPayment();
            created.setOrder(order);
            created.setMpPaymentId(payment.getId());
            return created;
        });
        record.setStatus(payment.getStatus());
        record.setStatusDetail(payment.getStatusDetail());
        record.setPaymentMethod(payment.getPaymentMethodId());
        record.setPaymentType(payment.getPaymentTypeId());
        record.setInstallments(payment.getInstallments());
        record.setLastFourDigits(payment.getCard() != null ? payment.getCard().getLastFourDigits() : null);
        record.setAmount(payment.getTransactionAmount() != null ? payment.getTransactionAmount().doubleValue() : null);
        record.setCurrency(payment.getCurrencyId());
        record.setPayerEmail(payment.getPayer() != null ? payment.getPayer().getEmail() : null);
        record.setDateApproved(toLocal(payment.getDateApproved()));
        record.setLiveMode(payment.isLiveMode());
        paymentRepository.save(record);

        boolean approved = "approved".equals(payment.getStatus());
        // CANCELADO: pagó después de vencer la reserva; se acepta igual y se descuenta el stock
        boolean payable = OrderStatus.PENDIENTE_PAGO.name().equals(order.getStatus())
                || OrderStatus.CANCELADO.name().equals(order.getStatus());
        if (approved && payable) {
            BigDecimal paid = payment.getTransactionAmount() == null ? BigDecimal.ZERO : payment.getTransactionAmount();
            BigDecimal total = order.getTotal() == null ? BigDecimal.ZERO : order.getTotal();
            if (paid.add(new BigDecimal("0.5")).compareTo(total) < 0) {
                log.warn("Pago {} por {} menor al total {} del pedido {}", payment.getId(), paid, total, orderId);
                return;
            }
            inventoryService.commit(order);
            couponService.markUsed(order.getId());
            if (order.getUser() != null) {
                cartRepository.deleteProducts(order.getUser().getId(), order.getOrderHasProducts().stream()
                        .map(i -> i.getProduct().getId()).toList());
            }
            order.setStatus(OrderStatus.EMPACANDO.name());
            order.setPaidAt(LocalDateTime.now());
            if (order.isPickup() && order.getPickupCode() == null) order.setPickupCode(OrderService.newPickupCode());
            orderRepository.save(order);
            notifier.paid(order);
        }
    }

    // página a la que vuelve Mercado Pago: actualiza el pago y abre la app
    public String returnPage(String result, Map<String, String> params) {
        Long paymentId = parseLong(firstNonBlank(params.get("payment_id"), params.get("collection_id")));
        if (paymentId != null) syncPayment(paymentId);

        Long orderId = parseLong(params.get("external_reference"));
        String query = "?status=" + result + (orderId != null ? "&order=" + orderId : "");
        String intentUrl = "intent://payment" + query
                + "#Intent;scheme=" + APP_SCHEME + ";package=" + APP_PACKAGE + ";end";

        String title = switch (result) {
            case "success" -> "¡Pago aprobado!";
            case "pending" -> "Pago pendiente";
            default -> "El pago no se completó";
        };
        return """
                <!DOCTYPE html>
                <html lang="es"><head><meta charset="utf-8">
                <meta name="viewport" content="width=device-width, initial-scale=1">
                <title>%s</title>
                <style>
                body{font-family:sans-serif;display:flex;flex-direction:column;align-items:center;justify-content:center;min-height:90vh;margin:0;padding:24px;text-align:center;color:#1C1B1F}
                a{display:inline-block;margin-top:24px;padding:14px 28px;border-radius:14px;background:#1A73B0;color:#fff;text-decoration:none;font-weight:bold}
                </style></head>
                <body><h2>%s</h2><p>Volviendo a la tienda…</p>
                <a href="%s">Volver a la app</a>
                <script>setTimeout(function(){location.href="%s";},300);</script>
                </body></html>
                """.formatted(title, title, intentUrl, intentUrl);
    }

    private MPRequestOptions options() {
        return MPRequestOptions.builder().accessToken(props.accessToken()).build();
    }

    private LocalDateTime toLocal(OffsetDateTime value) {
        return value == null ? null : value.atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
    }

    private static String str(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank() && !"null".equals(value)) return value;
        }
        return null;
    }

    private static Long parseLong(String value) {
        if (value == null) return null;
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
