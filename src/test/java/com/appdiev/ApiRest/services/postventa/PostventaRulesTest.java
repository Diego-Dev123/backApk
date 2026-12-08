package com.appdiev.ApiRest.services.postventa;

import com.appdiev.ApiRest.config.MercadoPagoProperties;
import com.appdiev.ApiRest.models.*;
import com.appdiev.ApiRest.repositories.OrderPaymentRepository;
import com.appdiev.ApiRest.repositories.OrderRefundRepository;
import com.appdiev.ApiRest.services.AuditService;
import com.appdiev.ApiRest.services.RefundService;
import com.appdiev.ApiRest.services.pricing.PricingService;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

// reglas críticas de posventa: tope de reembolso, flujo de estados y precio de preventa
class PostventaRulesTest {

    private final MercadoPagoProperties props = mock(MercadoPagoProperties.class);
    private final RefundService refunds = new RefundService(props, mock(OrderPaymentRepository.class),
            mock(OrderRefundRepository.class), mock(AuditService.class));

    private Order paidOrder(double amount, String refunded) {
        Order o = new Order();
        o.setId(7L);
        OrderPayment p = new OrderPayment();
        p.setStatus("approved");
        p.setAmount(amount);
        p.setMpPaymentId(99L);
        o.setPayments(List.of(p));
        o.setRefundedTotal(new BigDecimal(refunded));
        return o;
    }

    @Test
    void reembolsableDescuentaLoYaDevuelto() {
        assertEquals(new BigDecimal("70000"), refunds.refundable(paidOrder(100000, "30000")));
        assertEquals(BigDecimal.ZERO, refunds.refundable(paidOrder(100000, "100000")));
    }

    @Test
    void sinPagoAprobadoNoHayNadaQueReembolsar() {
        Order o = new Order();
        OrderPayment p = new OrderPayment();
        p.setStatus("rejected");
        p.setAmount(5000d);
        o.setPayments(List.of(p));
        assertEquals(BigDecimal.ZERO, refunds.refundable(o));
    }

    @Test
    void noSePuedeReembolsarMasDeLoPagado() {
        TransactionSynchronizationManager.initSynchronization();
        try {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> refunds.refund(paidOrder(50000, "0"), new BigDecimal("50001"), "x", null, null));
            assertTrue(e.getMessage().contains("supera"));
            assertThrows(IllegalArgumentException.class,
                    () -> refunds.refund(paidOrder(50000, "0"), BigDecimal.ZERO, "x", null, null));
            // el monto se valida antes de llamar a Mercado Pago
            verify(props, never()).accessToken();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void recogidaSoloPasaPorListoParaRecoger() {
        assertTrue(OrderStatus.EMPACANDO.canMoveTo(OrderStatus.LISTO_RECOGER));
        assertTrue(OrderStatus.EMPACANDO.canMoveTo(OrderStatus.EN_CAMINO));
        // la entrega de una recogida solo se confirma con el código, no a mano
        assertFalse(OrderStatus.LISTO_RECOGER.canMoveTo(OrderStatus.ENTREGADO));
        assertFalse(OrderStatus.REEMBOLSADO.canMoveTo(OrderStatus.EN_CAMINO));
    }

    @Test
    void preventaCobraSuPrecioSoloEnSuVentana() {
        Product p = new Product();
        p.setId(1L);
        p.setName("Tenis");
        p.setPrice(new BigDecimal("200000"));
        p.setPresalePrice(new BigDecimal("150000"));
        p.setPresaleStartAt(LocalDateTime.now().minusDays(1));
        p.setPresaleEndAt(LocalDateTime.now().plusDays(1));
        Category c = new Category();
        c.setId(1L);
        p.setCategory(c);
        assertEquals("PREVENTA", p.phase());
        assertEquals(0, new BigDecimal("150000.00").compareTo(
                PricingService.quote(List.of(p), Map.of(1L, 1L), new BigDecimal("19"), null).total()));

        p.setPresaleEndAt(LocalDateTime.now().minusHours(1));
        assertEquals("DISPONIBLE", p.phase());
        assertEquals(0, new BigDecimal("200000.00").compareTo(
                PricingService.quote(List.of(p), Map.of(1L, 1L), new BigDecimal("19"), null).total()));
    }

    @Test
    void lanzamientoFuturoNoSeVende() {
        Product p = new Product();
        p.setPrice(BigDecimal.TEN);
        p.setLaunchAt(LocalDateTime.now().plusDays(3));
        assertEquals("PROXIMAMENTE", p.phase());
    }
}
