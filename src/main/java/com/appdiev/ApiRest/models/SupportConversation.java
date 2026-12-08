package com.appdiev.ApiRest.models;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

// una conversación de soporte por cliente; los admins la atienden
@Entity
@Table(name = "support_conversations", uniqueConstraints = @UniqueConstraint(name = "uk_support_user", columnNames = "id_user"))
@Data
@NoArgsConstructor
public class SupportConversation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_user", nullable = false)
    private User user;

    @Column(name = "last_message", length = 200)
    private String lastMessage;

    @Column(name = "last_message_at")
    private LocalDateTime lastMessageAt;

    // no leídos por cada lado
    @Column(name = "unread_client", columnDefinition = "INT NOT NULL DEFAULT 0")
    private int unreadClient = 0;

    @Column(name = "unread_admin", columnDefinition = "INT NOT NULL DEFAULT 0")
    private int unreadAdmin = 0;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
