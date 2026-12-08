package com.appdiev.ApiRest.dto.returns;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class ReturnDtos {

    private ReturnDtos() {
    }

    public record ItemRequest(@JsonProperty("product_id") Long productId, Integer quantity) {
    }

    public record CreateRequest(@JsonProperty("order_id") Long orderId, String reason, String description,
                                List<ItemRequest> items) {
    }

    // aprobar: monto (vacío = lo solicitado) y si vuelve a bodega
    public record ApproveRequest(BigDecimal amount, Boolean restock, String note) {
    }

    public record RejectRequest(String note) {
    }

    // reembolso directo del admin sobre un pedido (sin devolución)
    public record RefundRequest(BigDecimal amount, String reason) {
    }

    public record Item(@JsonProperty("product_id") Long productId, String name, String image, int quantity,
                       @JsonProperty("unit_paid") BigDecimal unitPaid) {
    }

    public record Response(
            Long id,
            @JsonProperty("order_id") Long orderId,
            @JsonProperty("user_id") Long userId,
            @JsonProperty("user_name") String userName,
            String status,
            String reason,
            String description,
            @JsonProperty("requested_amount") BigDecimal requestedAmount,
            @JsonProperty("refund_amount") BigDecimal refundAmount,
            @JsonProperty("max_refundable") BigDecimal maxRefundable,
            boolean restock,
            @JsonProperty("admin_note") String adminNote,
            @JsonProperty("test_mode") boolean testMode,
            List<Item> items,
            List<String> evidences,
            @JsonProperty("created_at") LocalDateTime createdAt,
            @JsonProperty("resolved_at") LocalDateTime resolvedAt) {
    }

    // lo que el cliente todavía puede devolver de un pedido
    public record Returnable(@JsonProperty("order_id") Long orderId, boolean eligible, String message,
                             @JsonProperty("deadline") LocalDateTime deadline, List<Item> items) {
    }

    public record Refund(Long id, @JsonProperty("return_id") Long returnId, BigDecimal amount, String status,
                         String reason, @JsonProperty("test_mode") boolean testMode,
                         @JsonProperty("created_at") LocalDateTime createdAt) {
    }
}
