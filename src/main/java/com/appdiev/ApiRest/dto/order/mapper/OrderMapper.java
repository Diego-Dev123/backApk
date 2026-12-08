package com.appdiev.ApiRest.dto.order.mapper;

import com.appdiev.ApiRest.dto.address.mapper.AddressMapper;
import com.appdiev.ApiRest.dto.order.OrderClientResponse;
import com.appdiev.ApiRest.dto.order.OrderPaymentResponse;
import com.appdiev.ApiRest.dto.order.OrderProductResponse;
import com.appdiev.ApiRest.dto.order.OrderResponse;
import com.appdiev.ApiRest.dto.product.mapper.ProductMapper;
import com.appdiev.ApiRest.models.Order;
import com.appdiev.ApiRest.models.OrderHasProduct;
import com.appdiev.ApiRest.models.OrderPayment;
import com.appdiev.ApiRest.models.OrderStatus;
import com.appdiev.ApiRest.models.User;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class OrderMapper {

    @Autowired
    private AddressMapper addressMapper;

    @Autowired
    private ProductMapper productMapper;

    public OrderResponse toOrderResponse(Order order) {
        OrderResponse response = new OrderResponse();
        response.setId(order.getId());
        response.setIdUser(order.getUser().getId());
        response.setStatus(order.getStatus());
        response.setTotal(order.getTotal());
        response.setSubtotal(order.getSubtotal());
        response.setTaxTotal(order.getTaxTotal());
        response.setDiscountTotal(order.getDiscountTotal());
        response.setCouponCode(order.getCoupon() != null ? order.getCoupon().getCode() : null);
        if (OrderStatus.PENDIENTE_PAGO.name().equals(order.getStatus())) response.setReservedUntil(order.getReservedUntil());
        response.setCarrier(order.getCarrier());
        response.setTrackingNumber(order.getTrackingNumber());
        // el enlace de pago solo sirve mientras no esté pagado
        if (OrderStatus.PENDIENTE_PAGO.name().equals(order.getStatus())) {
            response.setPaymentUrl(order.getPaymentUrl());
        }
        response.setAddress(order.getAddress() == null ? null : addressMapper.toAddressResponse(order.getAddress()));
        response.setDeliveryMethod(order.getDeliveryMethod() == null ? "ENVIO" : order.getDeliveryMethod());
        response.setPickupPoint(order.getPickupPoint());
        response.setPickupCode(order.getPickupCode());
        response.setReadyAt(order.getReadyAt());
        response.setRefundedTotal(order.getRefundedTotal());
        response.setClient(toClient(order.getUser()));
        response.setProducts(order.getOrderHasProducts().stream().map(this::toOrderProductResponse).toList());
        response.setPayment(toPayment(mainPayment(order.getPayments())));
        response.setPaidAt(order.getPaidAt());
        response.setShippedAt(order.getShippedAt());
        response.setDeliveredAt(order.getDeliveredAt());
        response.setCreatedAt(order.getCreatedAT());
        response.setUpdatedAt(order.getUpdateAT());
        return response;
    }

    private OrderProductResponse toOrderProductResponse(OrderHasProduct item) {
        OrderProductResponse response = new OrderProductResponse();
        response.setProduct(productMapper.toProductResponse(item.getProduct()));
        response.setQuantity(item.getQuantity());
        // pedidos viejos sin precio guardado: se usa el actual
        response.setPrice(item.getPrice() != null ? item.getPrice() : item.getProduct().getPrice());
        response.setTaxRate(item.getTaxRate());
        response.setDiscount(item.getDiscount());
        return response;
    }

    private OrderClientResponse toClient(User user) {
        OrderClientResponse client = new OrderClientResponse();
        client.setId(user.getId());
        client.setName(user.getName());
        client.setLastname(user.getLastname());
        client.setEmail(user.getEmail());
        client.setPhone(user.getPhone());
        return client;
    }

    // el aprobado si lo hay; si no, el intento más reciente (la lista viene ordenada desc)
    private OrderPayment mainPayment(List<OrderPayment> payments) {
        if (payments == null || payments.isEmpty()) return null;
        return payments.stream()
                .filter(p -> "approved".equals(p.getStatus()) || "refunded".equals(p.getStatus())
                        || "partially_refunded".equals(p.getStatus()))
                .findFirst()
                .orElse(payments.get(0));
    }

    private OrderPaymentResponse toPayment(OrderPayment payment) {
        if (payment == null) return null;
        OrderPaymentResponse response = new OrderPaymentResponse();
        response.setMpPaymentId(payment.getMpPaymentId());
        response.setStatus(payment.getStatus());
        response.setStatusDetail(payment.getStatusDetail());
        response.setPaymentMethod(payment.getPaymentMethod());
        response.setPaymentType(payment.getPaymentType());
        response.setInstallments(payment.getInstallments());
        response.setLastFourDigits(payment.getLastFourDigits());
        response.setAmount(payment.getAmount());
        response.setCurrency(payment.getCurrency());
        response.setPayerEmail(payment.getPayerEmail());
        response.setDateApproved(payment.getDateApproved());
        response.setLiveMode(payment.isLiveMode());
        response.setAmountRefunded(payment.getAmountRefunded());
        response.setCreatedAt(payment.getCreatedAT());
        return response;
    }
}
