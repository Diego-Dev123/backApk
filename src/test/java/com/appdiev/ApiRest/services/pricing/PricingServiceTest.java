package com.appdiev.ApiRest.services.pricing;

import com.appdiev.ApiRest.models.Category;
import com.appdiev.ApiRest.models.Coupon;
import com.appdiev.ApiRest.models.Product;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PricingServiceTest {

    private static final BigDecimal IVA = new BigDecimal("19");

    private Product product(long id, String price, String rate, long categoryId) {
        Product p = new Product();
        p.setId(id);
        p.setName("P" + id);
        p.setPrice(new BigDecimal(price));
        p.setTaxRate(rate == null ? null : new BigDecimal(rate));
        Category c = new Category();
        c.setId(categoryId);
        p.setCategory(c);
        return p;
    }

    private Coupon coupon(String type, String value) {
        Coupon c = new Coupon();
        c.setType(type);
        c.setValue(new BigDecimal(value));
        return c;
    }

    // precio con IVA incluido: 119.000 = 100.000 base + 19.000 IVA (sin sumar IVA dos veces)
    @Test
    void ivaIncluidoNoSeDuplica() {
        Product p = product(1, "119000", null, 1);
        var q = PricingService.quote(List.of(p), Map.of(1L, 1L), IVA, null);
        assertEquals(0, new BigDecimal("119000").compareTo(q.total()));
        assertEquals(0, new BigDecimal("19000").compareTo(q.taxTotal()));
        assertEquals(0, new BigDecimal("100000").compareTo(q.subtotal()));
    }

    // tarifa propia del producto (exento 0 %) gana a la general
    @Test
    void tarifaPorProducto() {
        Product a = product(1, "10000", "0", 1);
        Product b = product(2, "10500", "5", 1);
        Map<Long, Long> qty = new LinkedHashMap<>();
        qty.put(1L, 2L);
        qty.put(2L, 1L);
        var q = PricingService.quote(List.of(a, b), qty, IVA, null);
        assertEquals(0, new BigDecimal("30500").compareTo(q.total()));
        assertEquals(0, new BigDecimal("500").compareTo(q.taxTotal()));
    }

    // porcentaje con tope y reparto exacto: la suma de descuentos por línea = descuento total
    @Test
    void cuponPorcentajeConTope() {
        Product a = product(1, "33333", null, 1);
        Product b = product(2, "66667", null, 1);
        Coupon c = coupon("PERCENT", "10");
        c.setMaxDiscount(new BigDecimal("5000"));
        Map<Long, Long> qty = new LinkedHashMap<>();
        qty.put(1L, 1L);
        qty.put(2L, 1L);
        var q = PricingService.quote(List.of(a, b), qty, IVA, c);
        assertEquals(0, new BigDecimal("5000").compareTo(q.discountTotal()));
        BigDecimal sum = q.lines().stream().map(PricingService.Line::discount).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, q.discountTotal().compareTo(sum));
        assertEquals(0, new BigDecimal("95000").compareTo(q.total()));
    }

    // fijo mayor que lo elegible: no deja totales negativos y solo toca la categoría restringida
    @Test
    void cuponFijoRestringidoPorCategoria() {
        Product a = product(1, "20000", null, 1);
        Product b = product(2, "50000", null, 2);
        Coupon c = coupon("FIXED", "999999");
        Category cat = new Category();
        cat.setId(1L);
        c.getCategories().add(cat);
        Map<Long, Long> qty = new LinkedHashMap<>();
        qty.put(1L, 1L);
        qty.put(2L, 1L);
        var q = PricingService.quote(List.of(a, b), qty, IVA, c);
        assertEquals(0, new BigDecimal("20000").compareTo(q.discountTotal()));
        assertEquals(0, new BigDecimal("50000").compareTo(q.total()));
        assertEquals(0, BigDecimal.ZERO.compareTo(q.lines().get(1).discount()));
    }
}
