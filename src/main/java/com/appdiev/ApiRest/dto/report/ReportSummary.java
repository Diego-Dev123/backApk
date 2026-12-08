package com.appdiev.ApiRest.dto.report;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

// cifras del periodo: ingresos con IVA, ventas netas (sin IVA), costos y ganancia
public record ReportSummary(
        LocalDate from,
        LocalDate to,
        BigDecimal revenue,
        @JsonProperty("net_sales") BigDecimal netSales,
        BigDecimal tax,
        BigDecimal discounts,
        BigDecimal costs,
        BigDecimal refunds,
        @JsonProperty("refunds_count") long refundsCount,
        // ingresos con IVA menos reembolsos
        @JsonProperty("revenue_after_refunds") BigDecimal revenueAfterRefunds,
        BigDecimal profit,
        long orders,
        long units,
        @JsonProperty("average_ticket") BigDecimal averageTicket,
        // pedidos con productos sin costo registrado: la ganancia es aproximada
        @JsonProperty("missing_cost_lines") long missingCostLines,
        List<Point> series,
        @JsonProperty("top_products") List<TopProduct> topProducts
) {
    public record Point(String label, BigDecimal revenue, long orders) {
    }

    public record TopProduct(Long id, String name, long units, BigDecimal revenue) {
    }
}
