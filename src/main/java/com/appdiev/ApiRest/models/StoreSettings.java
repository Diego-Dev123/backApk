package com.appdiev.ApiRest.models;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

// configuración única de la tienda (fila id = 1)
@Entity
@Table(name = "store_settings")
@Data
@NoArgsConstructor
public class StoreSettings {

    @Id
    private Long id = 1L;

    // IVA general de Colombia: 19 %
    @Column(name = "general_tax_rate", precision = 5, scale = 2, nullable = false)
    private BigDecimal generalTaxRate = new BigDecimal("19.00");

    // minutos que se aparta el stock mientras el cliente paga
    @Column(name = "reservation_minutes", nullable = false)
    private int reservationMinutes = 30;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt = LocalDateTime.now();
}
