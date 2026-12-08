package com.appdiev.ApiRest.services;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// cada minuto libera stock y cupones de pedidos sin pagar vencidos
@Component
public class ReservationExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(ReservationExpiryJob.class);
    private final OrderService orderService;

    public ReservationExpiryJob(OrderService orderService) {
        this.orderService = orderService;
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    public void run() {
        try {
            int n = orderService.expirePending();
            if (n > 0) log.info("{} pedidos sin pagar vencidos", n);
        } catch (Exception e) {
            log.warn("No se pudieron vencer reservas: {}", e.getMessage());
        }
    }
}
