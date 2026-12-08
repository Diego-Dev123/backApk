package com.appdiev.ApiRest.models;

import jakarta.persistence.*;
import lombok.Data;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Data
@Entity
@Table(name="users")
public class User implements UserDetails {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 255, nullable = false)
    private String name;

    @Column(length = 255, nullable = false)
    private String lastname;

    @Column(length = 255, nullable = false, unique = true)
    private String email;

    @Column(length =13,nullable = false)
    private String phone;

    @Column(length = 255, nullable = true)
    private String image;

    @Column(name = "notification_token",length = 255, nullable = true)
    private String notificationToken;

    @Column(length =255,nullable = false)
    private String password;

    // desactivado por un admin: no puede iniciar sesión
    @Column(name = "active", columnDefinition = "BIT(1) NOT NULL DEFAULT 1")
    private boolean active = true;

    // al subirla se invalidan todos los JWT emitidos (cambio de permisos, cierre remoto)
    @Column(name = "token_version", columnDefinition = "INT NOT NULL DEFAULT 0")
    private int tokenVersion = 0;

    // cuenta eliminada por el titular (datos anonimizados; pedidos se conservan por ley)
    @Column(name = "deleted_at")
    private java.time.LocalDateTime deletedAt;

    @Column(name = "last_login_at")
    private java.time.LocalDateTime lastLoginAt;

    // preferencias de privacidad (el historial queda en consent_records)
    @Column(name = "consent_marketing", columnDefinition = "BIT(1) NOT NULL DEFAULT 0")
    private boolean consentMarketing = false;

    @Column(name = "consent_personalization", columnDefinition = "BIT(1) NOT NULL DEFAULT 1")
    private boolean consentPersonalization = true;

    @Column(name = "consent_analytics", columnDefinition = "BIT(1) NOT NULL DEFAULT 0")
    private boolean consentAnalytics = false;

    @Column(name = "consent_push_promos", columnDefinition = "BIT(1) NOT NULL DEFAULT 0")
    private boolean consentPushPromos = false;

    @Column(name = "privacy_accepted_at")
    private java.time.LocalDateTime privacyAcceptedAt;

    @Column(name="created_at",nullable = false, updatable = false)
    private LocalDateTime createdAT = LocalDateTime.now();

    @Column(name="updated_at",nullable = false)
    private LocalDateTime updateAT = LocalDateTime.now();


    @OneToMany(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true)
    @lombok.EqualsAndHashCode.Exclude
    @lombok.ToString.Exclude
    private Set<UserHasRoles> UserHasRoles = new HashSet<>();

    public User(){}


    //metodo para actualizar
    @PreUpdate
    public void onUpdate(){
        this.updateAT = LocalDateTime.now();
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of();
    }

    @Override
    public String getUsername() {
        return this.email;
    }
}
