package com.appdiev.ApiRest.models;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "support_messages", indexes = @Index(name = "ix_support_msg_conv", columnList = "id_conversation, id"))
@Data
@NoArgsConstructor
public class SupportMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_conversation", nullable = false)
    private SupportConversation conversation;

    // null = mensaje del sistema (p. ej. cambio de una devolución)
    @Column(name = "id_sender")
    private Long senderId;

    @Column(name = "from_admin", columnDefinition = "BIT(1) NOT NULL DEFAULT 0")
    private boolean fromAdmin;

    @Column(columnDefinition = "TEXT")
    private String body;

    @Column(name = "image", length = 255)
    private String image;

    // contexto opcional: pedido o devolución de la que se habla
    @Column(name = "id_order")
    private Long orderId;

    @Column(name = "id_return")
    private Long returnId;

    @Column(name = "read_at")
    private LocalDateTime readAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
