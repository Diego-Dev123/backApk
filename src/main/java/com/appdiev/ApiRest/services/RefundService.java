package com.appdiev.ApiRest.services;

import com.appdiev.ApiRest.config.MercadoPagoProperties;
import com.appdiev.ApiRest.exceptions.ConflictException;
import com.appdiev.ApiRest.models.Order;
import com.appdiev.ApiRest.models.OrderPayment;
import com.appdiev.ApiRest.models.OrderRefund;
import com.appdiev.ApiRest.models.OrderStatus;
import com.appdiev.ApiRest.repositories.OrderPaymentRepository;
import com.appdiev.ApiRest.repositories.OrderRefundRepository;
import com.appdiev.ApiRest.utils.CurrentUser;
import com.mercadopago.client.payment.PaymentRefundClient;
import com.mercadopago.core.MPRequestOptions;
import com.mercadopago.exceptions.MPApiException;
import com.mercadopago.resources.payment.PaymentRefund;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

// reembolsos totales o parciales con Mercado Pago; también alimenta los reportes
@Service
public class RefundService implements ReportService.RefundTotals {

    private static final Logger log = LoggerFactory.getLogger(RefundService.class);

    private final MercadoPagoProperties props;
    private final OrderPaymentRepository payments;
    private final OrderRefundRepository refunds;
    private final AuditService audit;

    public RefundService(MercadoPagoProperties props, OrderPaymentRepository payments,
                         OrderRefundRepository refunds, AuditService audit) {
        this.props = props;
        this.payments = payments;
        this.refunds = refunds;
        this.audit = audit;
    }

    public OrderPayment approvedPayment(Order order) {
        return order.getPayments().stream().filter(p -> "approved".equals(p.getStatus())
                        || "refunded".equals(p.getStatus()) || "partially_refunded".equals(p.getStatus()))
                .findFirst().orElse(null);
    }

    public BigDecimal refundable(Order order) {
        OrderPayment p = approvedPayment(order);
        if (p == null || p.getAmount() == null) return BigDecimal.ZERO;
        BigDecimal paid = BigDecimal.valueOf(p.getAmount()).setScale(0, RoundingMode.HALF_UP);
        BigDecimal done = order.getRefundedTotal() == null ? BigDecimal.ZERO : order.getRefundedTotal();
        return paid.subtract(done).max(BigDecimal.ZERO);
    }

    // dentro de la transacción de quien llama (order ya bloqueado o validado); lanza si Mercado Pago lo rechaza
    // si Mercado Pago lo rechaza no se guardó nada: no se marca la transacción para deshacer
    @Transactional(propagation = Propagation.MANDATORY, noRollbackFor = ConflictException.class)
    public OrderRefund refund(Order order, BigDecimal amount, String reason, Long returnId, BigDecimal restockedCost) {
        if (amount == null || amount.signum() <= 0) throw new IllegalArgumentException("El monto debe ser mayor a 0");
        amount = amount.setScale(0, RoundingMode.HALF_UP);
        OrderPayment payment = approvedPayment(order);
        if (payment == null) throw new IllegalArgumentException("El pedido no tiene un pago aprobado para reembolsar");
        BigDecimal max = refundable(order);
        if (amount.compareTo(max) > 0) {
            throw new IllegalArgumentException("El monto supera lo disponible para reembolsar ($" + max.toPlainString() + ")");
        }
        if (!props.isConfigured()) throw new IllegalStateException("Mercado Pago no está configurado en el servidor");

        boolean total = amount.compareTo(max) == 0 && (order.getRefundedTotal() == null || order.getRefundedTotal().signum() == 0);
        PaymentRefund mp;
        try {
            // idempotencia: si se reintenta la misma petición Mercado Pago no reembolsa dos veces
            MPRequestOptions options = MPRequestOptions.builder()
                    .accessToken(props.accessToken())
                    .customHeaders(java.util.Map.of("X-Idempotency-Key", "dievapp-refund-" + order.getId() + "-"
                            + (order.getRefundedTotal() == null ? "0" : order.getRefundedTotal().toPlainString()) + "-" + amount.toPlainString()))
                    .build();
            mp = total ? new PaymentRefundClient().refund(payment.getMpPaymentId(), options)
                    : new PaymentRefundClient().refund(payment.getMpPaymentId(), amount, options);
        } catch (MPApiException e) {
            log.warn("Reembolso rechazado por Mercado Pago: {}", e.getApiResponse().getContent());
            throw new ConflictException("Mercado Pago rechazó el reembolso: " + mpMessage(e));
        } catch (Exception e) {
            throw new ConflictException("No se pudo contactar a Mercado Pago: " + e.getMessage());
        }

        OrderRefund r = new OrderRefund();
        r.setOrder(order);
        r.setReturnId(returnId);
        r.setMpRefundId(mp.getId());
        r.setMpPaymentId(payment.getMpPaymentId());
        r.setAmount(mp.getAmount() != null ? mp.getAmount() : amount);
        r.setStatus(mp.getStatus() == null ? "approved" : mp.getStatus());
        r.setReason(reason == null ? null : (reason.length() > 255 ? reason.substring(0, 255) : reason));
        r.setTestMode(!payment.isLiveMode());
        r.setRestockedCost(restockedCost == null ? BigDecimal.ZERO : restockedCost);
        r.setCreatedBy(CurrentUser.id());
        refunds.save(r);

        BigDecimal newTotal = (order.getRefundedTotal() == null ? BigDecimal.ZERO : order.getRefundedTotal()).add(r.getAmount());
        order.setRefundedTotal(newTotal);
        payment.setAmountRefunded(newTotal.doubleValue());
        boolean full = refundable(order).signum() == 0;
        payment.setStatus(full ? "refunded" : "partially_refunded");
        payments.save(payment);
        String before = order.getStatus();
        if (full) order.setStatus(OrderStatus.REEMBOLSADO.name());
        audit.record("REFUND", "ORDER", order.getId(),
                java.util.Map.of("status", before, "refunded_total", newTotal.subtract(r.getAmount())),
                java.util.Map.of("status", order.getStatus(), "refunded_total", newTotal, "mp_refund_id", String.valueOf(r.getMpRefundId())));
        return r;
    }

    private static String mpMessage(MPApiException e) {
        String c = e.getApiResponse() == null ? null : e.getApiResponse().getContent();
        if (c == null) return e.getMessage();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"message\"\\s*:\\s*\"([^\"]+)\"").matcher(c);
        return m.find() ? m.group(1) : "error " + e.getStatusCode();
    }

    @Override
    public BigDecimal between(LocalDateTime from, LocalDateTime to) {
        return refunds.sumBetween(from, to);
    }

    @Override
    public BigDecimal restockedCostBetween(LocalDateTime from, LocalDateTime to) {
        return refunds.restockedCostBetween(from, to);
    }

    @Override
    public long countBetween(LocalDateTime from, LocalDateTime to) {
        return refunds.countBetween(from, to);
    }
}
