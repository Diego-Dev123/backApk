package com.appdiev.ApiRest.models;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

// reseña verificada: solo de productos comprados y entregados; la calificación nunca la cambia el admin
@Entity
@Table(name = "reviews", uniqueConstraints = @UniqueConstraint(name = "uk_review_user_product", columnNames = {"id_user", "id_product"}))
@Data
@NoArgsConstructor
public class Review {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_user", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_product", nullable = false)
    private Product product;

    @Column(name = "id_order", nullable = false)
    private Long orderId;

    @Column(nullable = false, updatable = false)
    private int rating;

    @Column(length = 1000)
    private String comment;

    // moderación: oculta solo el comentario, la calificación sigue contando
    @Column(name = "comment_hidden", columnDefinition = "BIT(1) NOT NULL DEFAULT 0")
    private boolean commentHidden = false;

    @Column(name = "admin_reply", length = 1000)
    private String adminReply;

    @Column(name = "replied_at")
    private LocalDateTime repliedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
