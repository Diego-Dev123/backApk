package com.appdiev.ApiRest.controllers;

import com.appdiev.ApiRest.dto.order.OrderResponse;
import com.appdiev.ApiRest.dto.order.UpdateOrderRequest;
import com.appdiev.ApiRest.exceptions.ForbiddenException;
import com.appdiev.ApiRest.services.OrderService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

// los pedidos se crean al pagar (POST /payment/checkout), no aquí
@RestController
@RequestMapping("/orders")
public class OrderController {

    @Autowired
    private OrderService orderService;

    // resumen del carrito: IVA, cupón y stock calculados por el backend
    @org.springframework.web.bind.annotation.PostMapping("/quote")
    public ResponseEntity<?> quote(@RequestBody com.appdiev.ApiRest.dto.order.CreateOrderRequest request) {
        return ResponseEntity.ok(orderService.quote(request));
    }

    //cambiar estado (solo ADMIN, restringido en SecurityConfig)
    @PutMapping("/{id}/status")
    public ResponseEntity<?> updateStatus(
            @PathVariable Long id,
            @RequestBody UpdateOrderRequest request
    ){
        try {
            OrderResponse response = orderService.updateStatus(id, request);
            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (ForbiddenException e) {
            return error(HttpStatus.FORBIDDEN, e.getMessage());
        } catch (RuntimeException e) {
            return error(HttpStatus.NOT_FOUND, e.getMessage());
        }
    }

    // recogida en tienda: el admin escanea el QR o escribe pedido + código
    @org.springframework.web.bind.annotation.PostMapping("/pickup/confirm")
    public OrderResponse confirmPickup(@RequestBody Map<String, String> body) {
        Long orderId = null;
        try {
            if (body.get("order_id") != null) orderId = Long.parseLong(body.get("order_id").trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Número de pedido no válido");
        }
        return orderService.confirmPickup(body.get("payload"), orderId, body.get("code"));
    }

    // volver a comprar: precios y stock actuales
    @GetMapping("/{id}/reorder")
    public List<Map<String, Object>> reorder(@PathVariable Long id) {
        return orderService.reorder(id);
    }

    //listar todas, opcional ?status=EMPACANDO,PAGADO (solo ADMIN)
    @GetMapping
    public ResponseEntity<?> findAll(@RequestParam(required = false) String status){
        try {
            List<OrderResponse> response = orderService.findAll(status);
            return ResponseEntity.ok(response);
        } catch (RuntimeException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    //detalle (el dueño o un ADMIN)
    @GetMapping("/{id}")
    public ResponseEntity<?> findById(@PathVariable Long id){
        try {
            return ResponseEntity.ok(orderService.findById(id));
        } catch (ForbiddenException e) {
            return error(HttpStatus.FORBIDDEN, e.getMessage());
        } catch (RuntimeException e) {
            return error(HttpStatus.NOT_FOUND, e.getMessage());
        }
    }

    //obtener por usuario (el propio usuario o un ADMIN)
    @GetMapping("/user/{idUser}")
    public ResponseEntity<?> findByUserId(@PathVariable Long idUser){
        try {
            List<OrderResponse> response = orderService.findByUserId(idUser);
            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (ForbiddenException e) {
            return error(HttpStatus.FORBIDDEN, e.getMessage());
        } catch (RuntimeException e) {
            return error(HttpStatus.NOT_FOUND, e.getMessage());
        }
    }

    // datos inválidos (400), recurso ajeno (403) o inexistente (404), con el mismo formato de error que el resto de la API
    private ResponseEntity<?> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of(
                "message", message == null ? "Error" : message,
                "status", status.value()
        ));
    }
}
