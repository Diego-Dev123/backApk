package com.appdiev.ApiRest.models;

import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

// solicitud de devolución de un pedido entregado
@Entity
@Table(name = "return_requests")
@Data
@NoArgsConstructor
public class ReturnRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_order", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Order order;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_user", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(length = 30, nullable = false)
    private ReturnStatus status = ReturnStatus.SOLICITADA;

    // DEFECTUOSO, EQUIVOCADO, NO_COINCIDE, ARREPENTIMIENTO, OTRO
    @Column(length = 30, nullable = false)
    private String reason;

    @Column(length = 1000)
    private String description;

    // lo que pagó el cliente por las unidades devueltas
    @Column(name = "requested_amount", precision = 14, scale = 2)
    private BigDecimal requestedAmount;

    @Column(name = "refund_amount", precision = 14, scale = 2)
    private BigDecimal refundAmount;

    @Column(name = "restock", columnDefinition = "BIT(1) NOT NULL DEFAULT 0")
    private boolean restock;

    @Column(name = "admin_note", length = 1000)
    private String adminNote;

    @Column(name = "resolved_by")
    private Long resolvedBy;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @OneToMany(mappedBy = "returnRequest", cascade = CascadeType.ALL, orphanRemoval = true)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<ReturnItem> items = new ArrayList<>();

    // fotos del producto devuelto
    @ElementCollection
    @CollectionTable(name = "return_evidences", joinColumns = @JoinColumn(name = "id_return"))
    @Column(name = "image", length = 255)
    private List<String> evidences = new ArrayList<>();
}
