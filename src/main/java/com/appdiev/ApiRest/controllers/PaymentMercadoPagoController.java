package com.appdiev.ApiRest.controllers;

import com.appdiev.ApiRest.dto.order.CreateOrderRequest;
import com.appdiev.ApiRest.dto.order.OrderResponse;
import com.appdiev.ApiRest.dto.payment_mercadoPago.CheckoutResponse;
import com.appdiev.ApiRest.exceptions.ForbiddenException;
import com.appdiev.ApiRest.services.PaymentMercadoPagoService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/payment")
public class PaymentMercadoPagoController {

    private static final Set<String> RESULTS = Set.of("success", "failure", "pending");

    @Autowired
    private PaymentMercadoPagoService paymentMercadoPagoService;

    // crea el pedido con la dirección y productos elegidos y devuelve el enlace de pago
    @PostMapping("/checkout")
    public ResponseEntity<?> checkout(@RequestBody CreateOrderRequest request) {
        try {
            CheckoutResponse response = paymentMercadoPagoService.createCheckout(request);
            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (com.appdiev.ApiRest.exceptions.ConflictException e) {
            // sin stock suficiente
            return error(HttpStatus.CONFLICT, e.getMessage());
        } catch (ForbiddenException e) {
            return error(HttpStatus.FORBIDDEN, e.getMessage());
        } catch (IllegalStateException e) {
            return error(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
        } catch (RuntimeException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    // la app pide revisar el pago al volver de Mercado Pago
    @PostMapping("/orders/{id}/sync")
    public ResponseEntity<?> sync(@PathVariable Long id) {
        try {
            OrderResponse response = paymentMercadoPagoService.syncOrder(id);
            return ResponseEntity.ok(response);
        } catch (ForbiddenException e) {
            return error(HttpStatus.FORBIDDEN, e.getMessage());
        } catch (RuntimeException e) {
            return error(HttpStatus.NOT_FOUND, e.getMessage());
        }
    }

    // público: Mercado Pago avisa aquí cada cambio de un pago; siempre 200 para que no reintente sin fin
    @PostMapping("/webhook")
    public ResponseEntity<Void> webhook(
            @RequestParam Map<String, String> params,
            @RequestBody(required = false) Map<String, Object> body) {
        paymentMercadoPagoService.handleWebhook(params, body);
        return ResponseEntity.ok().build();
    }

    // público: back_urls del checkout; devuelve una página que reabre la app
    @GetMapping(value = "/return/{result}", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> paymentReturn(
            @PathVariable String result,
            @RequestParam Map<String, String> params) {
        String safeResult = RESULTS.contains(result) ? result : "failure";
        return ResponseEntity.ok(paymentMercadoPagoService.returnPage(safeResult, params));
    }

    private ResponseEntity<?> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of(
                "message", message == null ? "Error" : message,
                "status", status.value()
        ));
    }
}
