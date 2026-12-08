package com.appdiev.ApiRest.services;

import com.appdiev.ApiRest.dto.returns.ReturnDtos;
import com.appdiev.ApiRest.exceptions.ConflictException;
import com.appdiev.ApiRest.exceptions.ForbiddenException;
import com.appdiev.ApiRest.models.*;
import com.appdiev.ApiRest.repositories.OrderRepository;
import com.appdiev.ApiRest.repositories.OrderRefundRepository;
import com.appdiev.ApiRest.repositories.ReturnRequestRepository;
import com.appdiev.ApiRest.repositories.UserRepository;
import com.appdiev.ApiRest.services.support.SupportService;
import com.appdiev.ApiRest.utils.CurrentUser;
import com.appdiev.ApiRest.utils.ImageStorage;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.util.*;

// devoluciones: el cliente solicita desde un pedido entregado (o el chat); el admin aprueba con reembolso o rechaza
@Service
public class ReturnService {

    public static final int WINDOW_DAYS = 30;
    private static final Set<String> REASONS = Set.of("DEFECTUOSO", "EQUIVOCADO", "NO_COINCIDE", "ARREPENTIMIENTO", "OTRO");
    private static final List<ReturnStatus> ACTIVE = List.of(ReturnStatus.SOLICITADA, ReturnStatus.APROBADA, ReturnStatus.REEMBOLSO_FALLIDO);
    private static final int MAX_EVIDENCES = 5;

    private final ReturnRequestRepository returns;
    private final OrderRepository orders;
    private final OrderRefundRepository refundsRepo;
    private final UserRepository users;
    private final RefundService refunds;
    private final InventoryService inventory;
    private final AuditService audit;
    private final SupportService support;
    private final PushNotificationService push;

    public ReturnService(ReturnRequestRepository returns, OrderRepository orders, OrderRefundRepository refundsRepo,
                         UserRepository users, RefundService refunds, InventoryService inventory, AuditService audit,
                         SupportService support, PushNotificationService push) {
        this.returns = returns;
        this.orders = orders;
        this.refundsRepo = refundsRepo;
        this.users = users;
        this.refunds = refunds;
        this.inventory = inventory;
        this.audit = audit;
        this.support = support;
        this.push = push;
    }

    @Transactional(readOnly = true)
    public ReturnDtos.Returnable returnable(Long orderId) {
        Order order = ownOrder(orderId);
        String problem = eligibility(order);
        Map<Long, Integer> left = remaining(order);
        List<ReturnDtos.Item> items = order.getOrderHasProducts().stream()
                .filter(i -> left.getOrDefault(i.getProduct().getId(), 0) > 0)
                .map(i -> new ReturnDtos.Item(i.getProduct().getId(), i.getProduct().getName(),
                        ImageStorage.publicUrl(i.getProduct().getImage1()), left.get(i.getProduct().getId()), unitPaid(i)))
                .toList();
        if (problem == null && items.isEmpty()) problem = "Ya solicitaste la devolución de todos los productos";
        return new ReturnDtos.Returnable(orderId, problem == null, problem, deadline(order), items);
    }

    @Transactional
    public ReturnDtos.Response create(ReturnDtos.CreateRequest request) {
        if (request == null || request.orderId() == null) throw new IllegalArgumentException("El pedido es obligatorio");
        Order order = orders.findWithDetailById(request.orderId())
                .orElseThrow(() -> new IllegalArgumentException("El pedido no existe"));
        if (!order.getUser().getId().equals(CurrentUser.id())) throw new ForbiddenException("Este pedido no te pertenece");
        String problem = eligibility(order);
        if (problem != null) throw new IllegalArgumentException(problem);
        String reason = request.reason() == null ? "" : request.reason().trim().toUpperCase();
        if (!REASONS.contains(reason)) throw new IllegalArgumentException("Motivo no válido");
        String description = request.description() == null ? "" : request.description().trim();
        if (description.length() > 1000) throw new IllegalArgumentException("La descripción es demasiado larga");
        if (("DEFECTUOSO".equals(reason) || "OTRO".equals(reason)) && description.length() < 10) {
            throw new IllegalArgumentException("Cuéntanos con más detalle qué pasó (mínimo 10 caracteres)");
        }
        if (request.items() == null || request.items().isEmpty()) throw new IllegalArgumentException("Elige al menos un producto");

        Map<Long, Integer> left = remaining(order);
        ReturnRequest r = new ReturnRequest();
        r.setOrder(order);
        r.setUser(order.getUser());
        r.setReason(reason);
        r.setDescription(description.isEmpty() ? null : description);
        BigDecimal requested = BigDecimal.ZERO;
        Map<Long, Integer> merged = new LinkedHashMap<>();
        for (ReturnDtos.ItemRequest it : request.items()) {
            if (it == null || it.productId() == null || it.quantity() == null || it.quantity() <= 0) {
                throw new IllegalArgumentException("Cantidad no válida");
            }
            merged.merge(it.productId(), it.quantity(), Integer::sum);
        }
        for (Map.Entry<Long, Integer> e : merged.entrySet()) {
            OrderHasProduct line = order.getOrderHasProducts().stream()
                    .filter(i -> i.getProduct().getId().equals(e.getKey())).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("El producto no está en el pedido"));
            int max = left.getOrDefault(e.getKey(), 0);
            if (e.getValue() > max) {
                throw new IllegalArgumentException("Solo puedes devolver " + max + " de " + line.getProduct().getName());
            }
            ReturnItem item = new ReturnItem();
            item.setReturnRequest(r);
            item.setProduct(line.getProduct());
            item.setQuantity(e.getValue());
            item.setUnitPaid(unitPaid(line));
            item.setUnitCost(line.getUnitCost());
            r.getItems().add(item);
            requested = requested.add(item.getUnitPaid().multiply(BigDecimal.valueOf(e.getValue())));
        }
        r.setRequestedAmount(requested.min(refunds.refundable(order)).setScale(0, RoundingMode.HALF_UP));
        returns.save(r);
        audit.record("CREATE", "RETURN", r.getId(), null, Map.of("order_id", order.getId(), "reason", reason,
                "requested_amount", r.getRequestedAmount()));
        support.systemMessage(order.getUser().getId(), "Solicitaste la devolución #" + r.getId() + " del pedido #"
                + order.getId() + ". Te avisaremos cuando la revisemos.", order.getId(), r.getId());
        push.send(users.findNotificationTokensByRole("ADMIN"), "Nueva devolución #" + r.getId(),
                "Pedido #" + order.getId() + " · " + money(r.getRequestedAmount()),
                Map.of("type", "RETURN_CREATED", "return_id", String.valueOf(r.getId()), "audience", "admin"));
        return toDto(r);
    }

    @Transactional
    public ReturnDtos.Response addEvidence(Long id, MultipartFile file) {
        ReturnRequest r = returns.lockById(id).orElseThrow(() -> new IllegalArgumentException("La devolución no existe"));
        if (!r.getUser().getId().equals(CurrentUser.id())) throw new ForbiddenException("Esta devolución no te pertenece");
        if (r.getStatus() != ReturnStatus.SOLICITADA) throw new IllegalArgumentException("La devolución ya fue revisada");
        if (r.getEvidences().size() >= MAX_EVIDENCES) throw new IllegalArgumentException("Máximo " + MAX_EVIDENCES + " fotos");
        r.getEvidences().add(ImageStorage.save(file, "returns/" + r.getId()));
        return toDto(r);
    }

    @Transactional(readOnly = true)
    public List<ReturnDtos.Response> mine() {
        return returns.findByUserIdOrderByCreatedAtDesc(CurrentUser.id()).stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public List<ReturnDtos.Response> all(String status) {
        List<ReturnRequest> list;
        if (status == null || status.isBlank()) list = returns.findAllByOrderByCreatedAtDesc();
        else {
            List<ReturnStatus> s = Arrays.stream(status.split(",")).map(String::trim).map(String::toUpperCase)
                    .map(v -> {
                        try {
                            return ReturnStatus.valueOf(v);
                        } catch (IllegalArgumentException e) {
                            throw new IllegalArgumentException("Estado no válido: " + v);
                        }
                    }).toList();
            list = returns.findByStatusInOrderByCreatedAtDesc(s);
        }
        return list.stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public ReturnDtos.Response get(Long id) {
        ReturnRequest r = returns.findWithDetailById(id).orElseThrow(() -> new IllegalArgumentException("La devolución no existe"));
        if (!r.getUser().getId().equals(CurrentUser.id()) && !CurrentUser.isAdmin()) {
            throw new ForbiddenException("Esta devolución no te pertenece");
        }
        return toDto(r);
    }

    // aprueba y reembolsa en Mercado Pago; si vuelve a bodega repone el inventario
    @Transactional(noRollbackFor = ConflictException.class)
    public ReturnDtos.Response approve(Long id, ReturnDtos.ApproveRequest request) {
        ReturnRequest r = returns.lockById(id).orElseThrow(() -> new IllegalArgumentException("La devolución no existe"));
        if (!r.getStatus().open()) throw new IllegalArgumentException("La devolución ya fue resuelta");
        Order order = orders.findWithDetailById(r.getOrder().getId()).orElseThrow();
        BigDecimal amount = request == null || request.amount() == null ? r.getRequestedAmount() : request.amount();
        if (amount == null || amount.signum() <= 0) throw new IllegalArgumentException("El monto debe ser mayor a 0");
        boolean restock = request != null && Boolean.TRUE.equals(request.restock());
        String note = request == null || request.note() == null ? null : request.note().trim();
        if (note != null && note.length() > 1000) throw new IllegalArgumentException("La nota es demasiado larga");

        BigDecimal restockedCost = BigDecimal.ZERO;
        if (restock) {
            for (ReturnItem i : r.getItems()) {
                if (i.getUnitCost() != null) restockedCost = restockedCost.add(i.getUnitCost().multiply(BigDecimal.valueOf(i.getQuantity())));
            }
        }
        try {
            refunds.refund(order, amount, "Devolución #" + r.getId(), r.getId(), restockedCost);
        } catch (ConflictException e) {
            // Mercado Pago no lo aceptó: queda registrado para reintentar
            r.setStatus(ReturnStatus.REEMBOLSO_FALLIDO);
            r.setAdminNote(e.getMessage().length() > 1000 ? e.getMessage().substring(0, 1000) : e.getMessage());
            throw e;
        }
        if (restock) {
            for (ReturnItem i : r.getItems()) inventory.restock(i.getProduct(), i.getQuantity(), order.getId(), CurrentUser.id());
        }
        r.setStatus(ReturnStatus.APROBADA);
        r.setRefundAmount(amount.setScale(0, RoundingMode.HALF_UP));
        r.setRestock(restock);
        r.setAdminNote(note == null || note.isEmpty() ? null : note);
        r.setResolvedBy(CurrentUser.id());
        r.setResolvedAt(LocalDateTime.now());
        audit.record("APPROVE", "RETURN", r.getId(), Map.of("status", "SOLICITADA"),
                Map.of("status", "APROBADA", "refund_amount", r.getRefundAmount(), "restock", restock));
        String text = "Aprobamos tu devolución #" + r.getId() + ". Reembolsamos " + money(r.getRefundAmount())
                + " a tu medio de pago; puede tardar unos días hábiles en verse reflejado.";
        notifyClient(r, "Devolución aprobada", text, "RETURN_APPROVED");
        return toDto(r);
    }

    @Transactional
    public ReturnDtos.Response reject(Long id, ReturnDtos.RejectRequest request) {
        ReturnRequest r = returns.lockById(id).orElseThrow(() -> new IllegalArgumentException("La devolución no existe"));
        if (!r.getStatus().open()) throw new IllegalArgumentException("La devolución ya fue resuelta");
        String note = request == null || request.note() == null ? "" : request.note().trim();
        if (note.length() < 5) throw new IllegalArgumentException("Explica al cliente el motivo del rechazo");
        if (note.length() > 1000) throw new IllegalArgumentException("La nota es demasiado larga");
        r.setStatus(ReturnStatus.RECHAZADA);
        r.setAdminNote(note);
        r.setResolvedBy(CurrentUser.id());
        r.setResolvedAt(LocalDateTime.now());
        audit.record("REJECT", "RETURN", r.getId(), Map.of("status", "SOLICITADA"), Map.of("status", "RECHAZADA", "note", note));
        notifyClient(r, "Devolución no aprobada", "Revisamos tu devolución #" + r.getId() + " y no pudimos aprobarla: " + note,
                "RETURN_REJECTED");
        return toDto(r);
    }

    // reembolso manual del admin (p. ej. compensación) sin devolución de productos
    @Transactional
    public ReturnDtos.Refund refundOrder(Long orderId, ReturnDtos.RefundRequest request) {
        Order order = orders.findWithDetailById(orderId).orElseThrow(() -> new IllegalArgumentException("El pedido no existe"));
        if (request == null || request.reason() == null || request.reason().trim().length() < 5) {
            throw new IllegalArgumentException("Escribe el motivo del reembolso");
        }
        OrderRefund r = refunds.refund(order, request.amount(), request.reason().trim(), null, BigDecimal.ZERO);
        String text = "Te reembolsamos " + money(r.getAmount()) + " del pedido #" + order.getId() + ". Motivo: " + r.getReason();
        support.systemMessage(order.getUser().getId(), text, order.getId(), null);
        push.send(List.of(nz(order.getUser().getNotificationToken())), "Reembolso realizado", text,
                Map.of("type", "ORDER_REFUNDED", "order_id", String.valueOf(order.getId()), "audience", "client"));
        return toRefund(r);
    }

    @Transactional(readOnly = true)
    public List<ReturnDtos.Refund> refundsOf(Long orderId) {
        Order order = orders.findById(orderId).orElseThrow(() -> new IllegalArgumentException("El pedido no existe"));
        if (!order.getUser().getId().equals(CurrentUser.id()) && !CurrentUser.isAdmin()) {
            throw new ForbiddenException("Este pedido no te pertenece");
        }
        return refundsRepo.findByOrderIdOrderByCreatedAtDesc(orderId).stream().map(this::toRefund).toList();
    }

    private void notifyClient(ReturnRequest r, String title, String text, String type) {
        support.systemMessage(r.getUser().getId(), text, r.getOrder().getId(), r.getId());
        push.send(List.of(nz(r.getUser().getNotificationToken())), title, text,
                Map.of("type", type, "return_id", String.valueOf(r.getId()), "audience", "client"));
    }

    private Order ownOrder(Long orderId) {
        Order order = orders.findWithDetailById(orderId).orElseThrow(() -> new IllegalArgumentException("El pedido no existe"));
        if (!order.getUser().getId().equals(CurrentUser.id())) throw new ForbiddenException("Este pedido no te pertenece");
        return order;
    }

    private String eligibility(Order order) {
        if (!OrderStatus.ENTREGADO.name().equals(order.getStatus())) {
            return "Solo puedes devolver pedidos entregados";
        }
        LocalDateTime deadline = deadline(order);
        if (deadline != null && deadline.isBefore(LocalDateTime.now())) {
            return "El plazo de " + WINDOW_DAYS + " días para devolver este pedido ya venció";
        }
        if (refunds.refundable(order).signum() <= 0) return "Este pedido no tiene saldo para reembolsar";
        return null;
    }

    private LocalDateTime deadline(Order order) {
        LocalDateTime base = order.getDeliveredAt() != null ? order.getDeliveredAt() : order.getUpdateAT();
        return base == null ? null : base.plusDays(WINDOW_DAYS);
    }

    // unidades que aún no están en una devolución activa o aprobada
    private Map<Long, Integer> remaining(Order order) {
        Map<Long, Integer> left = new HashMap<>();
        order.getOrderHasProducts().forEach(i -> left.merge(i.getProduct().getId(), Math.toIntExact(i.getQuantity()), Integer::sum));
        for (ReturnRequest r : returns.findByOrderIdAndStatusIn(order.getId(), ACTIVE)) {
            for (ReturnItem i : r.getItems()) left.merge(i.getProduct().getId(), -i.getQuantity(), Integer::sum);
        }
        return left;
    }

    private static BigDecimal unitPaid(OrderHasProduct i) {
        BigDecimal price = i.getPrice() != null ? i.getPrice() : i.getProduct().getPrice();
        BigDecimal gross = price.multiply(BigDecimal.valueOf(i.getQuantity()));
        BigDecimal net = gross.subtract(i.getDiscount() == null ? BigDecimal.ZERO : i.getDiscount());
        return net.divide(BigDecimal.valueOf(i.getQuantity()), 0, RoundingMode.HALF_UP);
    }

    private ReturnDtos.Response toDto(ReturnRequest r) {
        Order o = r.getOrder();
        OrderPayment p = refunds.approvedPayment(o);
        List<ReturnDtos.Item> items = r.getItems().stream().map(i -> new ReturnDtos.Item(i.getProduct().getId(),
                i.getProduct().getName(), ImageStorage.publicUrl(i.getProduct().getImage1()), i.getQuantity(), i.getUnitPaid())).toList();
        return new ReturnDtos.Response(r.getId(), o.getId(), r.getUser().getId(),
                (r.getUser().getName() + " " + r.getUser().getLastname()).trim(), r.getStatus().name(), r.getReason(),
                r.getDescription(), r.getRequestedAmount(), r.getRefundAmount(), refunds.refundable(o), r.isRestock(),
                r.getAdminNote(), p != null && !p.isLiveMode(), items,
                r.getEvidences().stream().map(ImageStorage::publicUrl).toList(), r.getCreatedAt(), r.getResolvedAt());
    }

    private ReturnDtos.Refund toRefund(OrderRefund r) {
        return new ReturnDtos.Refund(r.getId(), r.getReturnId(), r.getAmount(), r.getStatus(), r.getReason(),
                r.isTestMode(), r.getCreatedAt());
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private static String money(BigDecimal value) {
        NumberFormat f = NumberFormat.getNumberInstance(Locale.forLanguageTag("es-CO"));
        f.setMaximumFractionDigits(0);
        return "$ " + f.format(value == null ? 0 : value);
    }
}
