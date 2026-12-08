package com.appdiev.ApiRest.services;

import com.appdiev.ApiRest.dto.report.ReportSummary;
import com.appdiev.ApiRest.models.Order;
import com.appdiev.ApiRest.models.OrderHasProduct;
import com.appdiev.ApiRest.models.OrderStatus;
import com.appdiev.ApiRest.repositories.OrderRepository;
import com.appdiev.ApiRest.utils.XlsxWriter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;

@Service
@RequiredArgsConstructor
public class ReportService {

    // pedidos cobrados
    public static final List<String> PAID = List.of(
            OrderStatus.EMPACANDO.name(), OrderStatus.EN_CAMINO.name(), OrderStatus.ENTREGADO.name(), OrderStatus.PAGADO.name(),
            OrderStatus.LISTO_RECOGER.name(), OrderStatus.REEMBOLSADO.name());

    private final OrderRepository orderRepository;
    private final RefundTotals refundTotals;

    @Transactional(readOnly = true)
    public ReportSummary summary(LocalDate from, LocalDate to) {
        LocalDate start = from != null ? from : LocalDate.now().minusDays(29);
        LocalDate end = to != null ? to : LocalDate.now();
        if (end.isBefore(start)) throw new IllegalArgumentException("La fecha final es anterior a la inicial");
        if (ChronoUnit.DAYS.between(start, end) > 731) throw new IllegalArgumentException("El rango máximo es de 2 años");

        List<Order> orders = orderRepository.findPaidBetween(PAID, start.atStartOfDay(), end.plusDays(1).atStartOfDay());
        BigDecimal revenue = BigDecimal.ZERO, tax = BigDecimal.ZERO, discounts = BigDecimal.ZERO, costs = BigDecimal.ZERO;
        long units = 0, missingCost = 0;
        Map<Long, long[]> unitsByProduct = new HashMap<>();
        Map<Long, BigDecimal> revenueByProduct = new HashMap<>();
        Map<Long, String> names = new HashMap<>();
        boolean monthly = ChronoUnit.DAYS.between(start, end) > 92;
        Function<LocalDateTime, String> bucket = d -> monthly ? d.toLocalDate().withDayOfMonth(1).toString().substring(0, 7) : d.toLocalDate().toString();
        TreeMap<String, BigDecimal> seriesRevenue = new TreeMap<>();
        TreeMap<String, Long> seriesOrders = new TreeMap<>();
        // todas las fechas del rango aparecen aunque no haya ventas
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            String key = bucket.apply(d.atStartOfDay());
            seriesRevenue.putIfAbsent(key, BigDecimal.ZERO);
            seriesOrders.putIfAbsent(key, 0L);
        }

        for (Order o : orders) {
            BigDecimal total = nz(o.getTotal());
            if (o.getTotal() == null) {
                // pedidos viejos sin total guardado
                total = o.getOrderHasProducts().stream()
                        .map(i -> nz(i.getPrice() != null ? i.getPrice() : i.getProduct().getPrice()).multiply(BigDecimal.valueOf(i.getQuantity())))
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
            }
            revenue = revenue.add(total);
            tax = tax.add(nz(o.getTaxTotal()));
            discounts = discounts.add(nz(o.getDiscountTotal()));
            String key = bucket.apply(o.getPaidAt() != null ? o.getPaidAt() : o.getCreatedAT());
            seriesRevenue.merge(key, total, BigDecimal::add);
            seriesOrders.merge(key, 1L, Long::sum);
            for (OrderHasProduct item : o.getOrderHasProducts()) {
                long q = item.getQuantity();
                units += q;
                Long pid = item.getProduct().getId();
                names.put(pid, item.getProduct().getName());
                unitsByProduct.computeIfAbsent(pid, k -> new long[1])[0] += q;
                BigDecimal line = nz(item.getPrice() != null ? item.getPrice() : item.getProduct().getPrice())
                        .multiply(BigDecimal.valueOf(q)).subtract(nz(item.getDiscount()));
                revenueByProduct.merge(pid, line, BigDecimal::add);
                BigDecimal unitCost = item.getUnitCost() != null ? item.getUnitCost() : item.getProduct().getCostPrice();
                if (unitCost == null) missingCost++;
                else costs = costs.add(unitCost.multiply(BigDecimal.valueOf(q)));
            }
        }
        BigDecimal refunds = refundTotals.between(start.atStartOfDay(), end.plusDays(1).atStartOfDay());
        // lo que volvió a bodega deja de ser costo de lo vendido
        costs = costs.subtract(refundTotals.restockedCostBetween(start.atStartOfDay(), end.plusDays(1).atStartOfDay())).max(BigDecimal.ZERO);
        long refundCount = refundTotals.countBetween(start.atStartOfDay(), end.plusDays(1).atStartOfDay());
        BigDecimal netSales = revenue.subtract(tax);
        // reembolsos se restan sin IVA (el IVA devuelto no es ingreso)
        BigDecimal refundsNet = revenue.signum() == 0 ? refunds
                : refunds.multiply(netSales).divide(revenue, 2, RoundingMode.HALF_UP);
        BigDecimal profit = netSales.subtract(costs).subtract(refundsNet);
        BigDecimal avg = orders.isEmpty() ? BigDecimal.ZERO : revenue.divide(BigDecimal.valueOf(orders.size()), 0, RoundingMode.HALF_UP);

        List<ReportSummary.Point> series = seriesRevenue.entrySet().stream()
                .map(e -> new ReportSummary.Point(e.getKey(), e.getValue(), seriesOrders.getOrDefault(e.getKey(), 0L))).toList();
        List<ReportSummary.TopProduct> top = revenueByProduct.entrySet().stream()
                .sorted(Map.Entry.<Long, BigDecimal>comparingByValue().reversed())
                .limit(10)
                .map(e -> new ReportSummary.TopProduct(e.getKey(), names.get(e.getKey()), unitsByProduct.get(e.getKey())[0], e.getValue()))
                .toList();
        return new ReportSummary(start, end, revenue, netSales, tax, discounts, costs, refunds, refundCount,
                revenue.subtract(refunds), profit, orders.size(), units, avg, missingCost, series, top);
    }

    @Transactional(readOnly = true)
    public byte[] excel(LocalDate from, LocalDate to) throws IOException {
        ReportSummary s = summary(from, to);
        XlsxWriter x = new XlsxWriter();
        List<List<Object>> r = x.sheet("Resumen");
        r.add(List.of("Reporte de ventas", s.from() + " a " + s.to()));
        r.add(List.of());
        r.add(List.of("Ingresos (con IVA)", s.revenue()));
        r.add(List.of("Ventas netas (sin IVA)", s.netSales()));
        r.add(List.of("IVA", s.tax()));
        r.add(List.of("Descuentos", s.discounts()));
        r.add(List.of("Costos", s.costs()));
        r.add(List.of("Reembolsos", s.refunds()));
        r.add(List.of("Reembolsos (cantidad)", s.refundsCount()));
        r.add(List.of("Ingresos netos de reembolsos", s.revenueAfterRefunds()));
        r.add(List.of("Ganancia", s.profit()));
        r.add(List.of("Pedidos", s.orders()));
        r.add(List.of("Unidades", s.units()));
        r.add(List.of("Ticket promedio", s.averageTicket()));
        List<List<Object>> d = x.sheet("Por fecha");
        d.add(List.of("Fecha", "Ingresos", "Pedidos"));
        s.series().forEach(p -> d.add(List.of(p.label(), p.revenue(), p.orders())));
        List<List<Object>> t = x.sheet("Más vendidos");
        t.add(List.of("Producto", "Unidades", "Ingresos"));
        s.topProducts().forEach(p -> t.add(List.of(p.name(), p.units(), p.revenue())));
        return x.build();
    }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    // total reembolsado en un rango; lo implementa el módulo de devoluciones
    public interface RefundTotals {
        BigDecimal between(LocalDateTime from, LocalDateTime to);

        BigDecimal restockedCostBetween(LocalDateTime from, LocalDateTime to);

        long countBetween(LocalDateTime from, LocalDateTime to);
    }
}
