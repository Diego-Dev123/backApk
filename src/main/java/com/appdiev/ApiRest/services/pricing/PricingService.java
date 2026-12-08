package com.appdiev.ApiRest.services.pricing;

import com.appdiev.ApiRest.models.Coupon;
import com.appdiev.ApiRest.models.Product;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// cálculo puro de totales. El precio guardado en el producto es SIN IVA: el precio al cliente es
// precio + IVA (redondeado a pesos). El descuento se reparte sobre ese precio final y el IVA se recalcula sobre lo neto.
public final class PricingService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private PricingService() {
    }

    public record Line(Product product, long quantity, BigDecimal unitPrice, BigDecimal taxRate,
                       BigDecimal gross, BigDecimal discount, BigDecimal tax, BigDecimal base, BigDecimal net) {
    }

    public record Quote(List<Line> lines, BigDecimal grossTotal, BigDecimal subtotal, BigDecimal taxTotal,
                        BigDecimal discountTotal, BigDecimal total) {
    }

    // tarifa del producto o la general de la tienda
    public static BigDecimal rateOf(Product p, BigDecimal generalRate) {
        BigDecimal rate = p.getTaxRate() != null ? p.getTaxRate() : generalRate;
        return rate == null ? BigDecimal.ZERO : rate;
    }

    // precio sin IVA + IVA, en pesos enteros (Mercado Pago cobra COP sin centavos)
    public static BigDecimal withTax(BigDecimal base, BigDecimal rate) {
        if (base == null) return BigDecimal.ZERO;
        BigDecimal r = rate == null ? BigDecimal.ZERO : rate;
        return base.multiply(HUNDRED.add(r)).divide(HUNDRED, 0, RoundingMode.HALF_UP).setScale(2, RoundingMode.HALF_UP);
    }

    // lo que paga el cliente por una unidad hoy (preventa u oferta incluida)
    public static BigDecimal finalPrice(Product p, BigDecimal generalRate) {
        return withTax(p.effectivePrice(), rateOf(p, generalRate));
    }

    // coupon ya validado (o null); quantities en el mismo orden que products
    public static Quote quote(List<Product> products, Map<Long, Long> quantities, BigDecimal generalRate, Coupon coupon) {
        List<BigDecimal> gross = new ArrayList<>();
        BigDecimal grossTotal = BigDecimal.ZERO;
        BigDecimal eligibleTotal = BigDecimal.ZERO;
        for (Product p : products) {
            BigDecimal g = finalPrice(p, generalRate).multiply(BigDecimal.valueOf(quantities.get(p.getId())));
            gross.add(g);
            grossTotal = grossTotal.add(g);
            if (coupon != null && appliesTo(coupon, p)) eligibleTotal = eligibleTotal.add(g);
        }

        BigDecimal discountTotal = coupon == null ? BigDecimal.ZERO : discountFor(coupon, eligibleTotal);

        // reparto proporcional; la última línea elegible se lleva el residuo del redondeo
        List<Line> lines = new ArrayList<>();
        BigDecimal assigned = BigDecimal.ZERO;
        int lastEligible = -1;
        for (int i = 0; i < products.size(); i++) {
            if (coupon != null && appliesTo(coupon, products.get(i))) lastEligible = i;
        }
        BigDecimal subtotal = BigDecimal.ZERO, taxTotal = BigDecimal.ZERO, total = BigDecimal.ZERO;
        for (int i = 0; i < products.size(); i++) {
            Product p = products.get(i);
            BigDecimal g = gross.get(i);
            BigDecimal d = BigDecimal.ZERO;
            if (discountTotal.signum() > 0 && appliesTo(coupon, p)) {
                d = i == lastEligible
                        ? discountTotal.subtract(assigned)
                        : discountTotal.multiply(g).divide(eligibleTotal, 0, RoundingMode.HALF_UP);
                assigned = assigned.add(d);
            }
            BigDecimal rate = rateOf(p, generalRate);
            BigDecimal net = g.subtract(d);
            BigDecimal tax = net.multiply(rate).divide(HUNDRED.add(rate), 2, RoundingMode.HALF_UP);
            BigDecimal base = net.subtract(tax);
            lines.add(new Line(p, quantities.get(p.getId()), finalPrice(p, generalRate), rate, g, d, tax, base, net));
            subtotal = subtotal.add(base);
            taxTotal = taxTotal.add(tax);
            total = total.add(net);
        }
        return new Quote(lines, grossTotal, subtotal, taxTotal, discountTotal, total);
    }

    // en pesos enteros: Mercado Pago cobra COP sin centavos
    public static BigDecimal discountFor(Coupon coupon, BigDecimal eligible) {
        if (eligible.signum() <= 0) return BigDecimal.ZERO;
        BigDecimal d;
        if ("PERCENT".equals(coupon.getType())) {
            d = eligible.multiply(coupon.getValue()).divide(HUNDRED, 0, RoundingMode.HALF_UP);
            if (coupon.getMaxDiscount() != null && d.compareTo(coupon.getMaxDiscount()) > 0) d = coupon.getMaxDiscount();
        } else {
            d = coupon.getValue();
        }
        d = d.min(eligible).setScale(0, RoundingMode.HALF_UP);
        return d.max(BigDecimal.ZERO);
    }

    public static boolean appliesTo(Coupon coupon, Product product) {
        if (coupon == null) return false;
        boolean noRestrictions = coupon.getProducts().isEmpty() && coupon.getCategories().isEmpty();
        if (noRestrictions) return true;
        boolean byProduct = coupon.getProducts().stream().anyMatch(p -> p.getId().equals(product.getId()));
        boolean byCategory = product.getCategory() != null && coupon.getCategories().stream()
                .anyMatch(c -> c.getId().equals(product.getCategory().getId()));
        return byProduct || byCategory;
    }

    public static BigDecimal money(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value.setScale(2, RoundingMode.HALF_UP);
    }
}
