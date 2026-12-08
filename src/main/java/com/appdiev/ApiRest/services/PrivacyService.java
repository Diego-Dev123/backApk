package com.appdiev.ApiRest.services;

import com.appdiev.ApiRest.models.*;
import com.appdiev.ApiRest.repositories.*;
import com.appdiev.ApiRest.utils.CurrentUser;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

// centro de privacidad: consentimientos, sesiones, exportación y eliminación de la cuenta (Ley 1581 de 2012)
@Service
public class PrivacyService {

    private final UserRepository users;
    private final UserSessionRepository sessions;
    private final ConsentRecordRepository consents;
    private final SessionService sessionService;
    private final PasswordEncoder encoder;
    private final AddressRepository addresses;
    private final OrderRepository orders;
    private final ReviewRepository reviews;
    private final FavoriteRepository favorites;
    private final SupportMessageRepository supportMessages;
    private final ReturnRequestRepository returns;
    private final ProductReminderRepository reminders;
    private final UserHasRolesRespository userRoles;
    private final OrderService orderService;
    private final InventoryService inventory;
    private final CouponService coupons;
    private final AuditService audit;
    @org.springframework.beans.factory.annotation.Autowired
    private com.appdiev.ApiRest.repositories.CartItemRepository cartItems;

    public PrivacyService(UserRepository users, UserSessionRepository sessions, ConsentRecordRepository consents,
                          SessionService sessionService, PasswordEncoder encoder, AddressRepository addresses,
                          OrderRepository orders, ReviewRepository reviews, FavoriteRepository favorites,
                          SupportMessageRepository supportMessages, ReturnRequestRepository returns,
                          ProductReminderRepository reminders, UserHasRolesRespository userRoles,
                          OrderService orderService, InventoryService inventory, CouponService coupons, AuditService audit) {
        this.users = users;
        this.sessions = sessions;
        this.consents = consents;
        this.sessionService = sessionService;
        this.encoder = encoder;
        this.addresses = addresses;
        this.orders = orders;
        this.reviews = reviews;
        this.favorites = favorites;
        this.supportMessages = supportMessages;
        this.returns = returns;
        this.reminders = reminders;
        this.userRoles = userRoles;
        this.orderService = orderService;
        this.inventory = inventory;
        this.coupons = coupons;
        this.audit = audit;
    }

    public record Consents(boolean marketing, boolean personalization, boolean analytics,
                           @JsonProperty("push_promos") boolean pushPromos,
                           @JsonProperty("privacy_accepted_at") LocalDateTime privacyAcceptedAt) {
    }

    public record ConsentHistory(String type, boolean granted, @JsonProperty("created_at") LocalDateTime createdAt) {
    }

    public record Session(String id, String device, String ip, @JsonProperty("created_at") LocalDateTime createdAt,
                          @JsonProperty("last_seen_at") LocalDateTime lastSeenAt, boolean current) {
    }

    public record DeleteRequest(String password, String confirmation) {
    }

    @Transactional(readOnly = true)
    public Consents consents() {
        User u = users.findById(CurrentUser.id()).orElseThrow();
        return new Consents(u.isConsentMarketing(), u.isConsentPersonalization(), u.isConsentAnalytics(),
                u.isConsentPushPromos(), u.getPrivacyAcceptedAt());
    }

    @Transactional(readOnly = true)
    public List<ConsentHistory> history() {
        return consents.findByUserIdOrderByCreatedAtDesc(CurrentUser.id()).stream()
                .map(c -> new ConsentHistory(c.getType(), c.isGranted(), c.getCreatedAt())).toList();
    }

    @Transactional
    public Consents updateConsents(Consents in, HttpServletRequest request) {
        User u = users.findById(CurrentUser.id()).orElseThrow();
        String ip = SessionService.ipOf(request);
        log(u, "MARKETING", u.isConsentMarketing(), in.marketing(), ip);
        log(u, "PERSONALIZATION", u.isConsentPersonalization(), in.personalization(), ip);
        log(u, "ANALYTICS", u.isConsentAnalytics(), in.analytics(), ip);
        log(u, "PUSH_PROMOS", u.isConsentPushPromos(), in.pushPromos(), ip);
        u.setConsentMarketing(in.marketing());
        u.setConsentPersonalization(in.personalization());
        u.setConsentAnalytics(in.analytics());
        u.setConsentPushPromos(in.pushPromos());
        if (u.getPrivacyAcceptedAt() == null) {
            u.setPrivacyAcceptedAt(LocalDateTime.now());
            log(u, "PRIVACY_POLICY", false, true, ip);
        }
        users.save(u);
        return consents();
    }

    private void log(User u, String type, boolean before, boolean after, String ip) {
        if (before == after) return;
        ConsentRecord r = new ConsentRecord();
        r.setUserId(u.getId());
        r.setType(type);
        r.setGranted(after);
        r.setIp(ip);
        consents.save(r);
    }

    @Transactional(readOnly = true)
    public List<Session> sessions() {
        String current = CurrentUser.sessionId();
        return sessions.live(CurrentUser.id(), LocalDateTime.now()).stream()
                .map(s -> new Session(s.getId(), s.getDevice(), maskIp(s.getIp()), s.getCreatedAt(), s.getLastSeenAt(),
                        s.getId().equals(current))).toList();
    }

    @Transactional
    public void closeSession(String id) {
        UserSession s = sessions.findById(id).orElseThrow(() -> new IllegalArgumentException("La sesión no existe"));
        if (!s.getUserId().equals(CurrentUser.id())) throw new IllegalArgumentException("La sesión no existe");
        sessionService.revoke(id);
    }

    @Transactional
    public int closeOthers() {
        String current = CurrentUser.sessionId();
        Long userId = CurrentUser.id();
        // sesiones viejas sin "sid": solo se invalidan subiendo la versión del token
        if (current == null) {
            User u = users.findById(userId).orElseThrow();
            u.setTokenVersion(u.getTokenVersion() + 1);
            sessionService.revokeAll(userId);
            return -1;
        }
        return sessionService.revokeOthers(userId, current);
    }

    @Transactional
    public void logout() {
        String current = CurrentUser.sessionId();
        if (current != null) sessionService.revoke(current);
    }

    // copia de los datos personales del titular (JSON)
    @Transactional(readOnly = true)
    public Map<String, Object> export() {
        User u = users.findById(CurrentUser.id()).orElseThrow();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("generated_at", LocalDateTime.now().toString());
        out.put("controller", "Dievapp");
        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("id", u.getId());
        profile.put("name", u.getName());
        profile.put("lastname", u.getLastname());
        profile.put("email", u.getEmail());
        profile.put("phone", u.getPhone());
        profile.put("created_at", String.valueOf(u.getCreatedAT()));
        profile.put("last_login_at", String.valueOf(u.getLastLoginAt()));
        out.put("profile", profile);
        out.put("consents", consents());
        out.put("consent_history", history());
        out.put("addresses", addresses.findByUserId(u.getId()).stream()
                .map(a -> Map.of("id", a.getId(), "address", String.valueOf(a.getAddress()),
                        "neighborhood", String.valueOf(a.getNeighborhood()))).toList());
        out.put("orders", orders.findByUserIdOrderByCreatedATDesc(u.getId()).stream().map(o -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", o.getId());
            m.put("status", o.getStatus());
            m.put("total", o.getTotal());
            m.put("created_at", String.valueOf(o.getCreatedAT()));
            m.put("items", o.getOrderHasProducts().stream().map(i -> Map.of("product", i.getProduct().getName(),
                    "quantity", i.getQuantity(), "price", String.valueOf(i.getPrice()))).toList());
            return m;
        }).toList());
        out.put("reviews", reviews.findByUserIdOrderByCreatedAtDesc(u.getId()).stream()
                .map(r -> Map.of("product_id", r.getProduct().getId(), "rating", r.getRating(),
                        "comment", String.valueOf(r.getComment()), "created_at", String.valueOf(r.getCreatedAt()))).toList());
        out.put("favorites", favorites.findByUserIdOrderByCreatedAtDesc(u.getId()).stream()
                .map(f -> f.getProduct().getId()).toList());
        out.put("returns", returns.findByUserIdOrderByCreatedAtDesc(u.getId()).stream()
                .map(r -> Map.of("id", r.getId(), "order_id", r.getOrder().getId(), "status", r.getStatus().name(),
                        "reason", r.getReason(), "created_at", String.valueOf(r.getCreatedAt()))).toList());
        out.put("support_messages", supportMessages.findByConversationUserIdOrderByIdAsc(u.getId()).stream()
                .map(m -> Map.of("from", m.getSenderId() == null ? "sistema" : m.isFromAdmin() ? "soporte" : "tú",
                        "body", String.valueOf(m.getBody()), "created_at", String.valueOf(m.getCreatedAt()))).toList());
        out.put("sessions", sessions());
        return out;
    }

    // elimina la cuenta: exige la contraseña; los pedidos se conservan anonimizados (obligación contable)
    @Transactional
    public void deleteAccount(DeleteRequest request) {
        User u = users.findById(CurrentUser.id()).orElseThrow();
        if (request == null || request.password() == null || !encoder.matches(request.password(), u.getPassword())) {
            throw new IllegalArgumentException("La contraseña no es correcta");
        }
        if (!"ELIMINAR".equalsIgnoreCase(String.valueOf(request.confirmation()).trim())) {
            throw new IllegalArgumentException("Escribe ELIMINAR para confirmar");
        }
        boolean admin = CurrentUser.isAdmin();
        if (admin && countAdmins() <= 1) {
            throw new IllegalArgumentException("Eres el único administrador: asigna otro antes de eliminar tu cuenta");
        }
        // pedidos sin pagar: se liberan stock y cupones
        for (Order o : orders.findByUserIdOrderByCreatedATDesc(u.getId())) {
            if (OrderStatus.PENDIENTE_PAGO.name().equals(o.getStatus())) {
                inventory.release(o);
                coupons.release(o.getId());
                o.setStatus(OrderStatus.CANCELADO.name());
            }
        }
        favorites.deleteAll(favorites.findByUserIdOrderByCreatedAtDesc(u.getId()));
        cartItems.deleteAllByUser(u.getId());
        reminders.deleteByUserId(u.getId());
        audit.record("DELETE_ACCOUNT", "USER", u.getId(), null, Map.of("deleted", true));
        u.setName("Usuario");
        u.setLastname("eliminado");
        u.setEmail("eliminado-" + u.getId() + "-" + UUID.randomUUID().toString().substring(0, 8) + "@dievapp.invalid");
        u.setPhone("0000000000");
        u.setImage(null);
        u.setNotificationToken(null);
        u.setPassword(encoder.encode(UUID.randomUUID().toString()));
        u.setActive(false);
        u.setConsentMarketing(false);
        u.setConsentAnalytics(false);
        u.setConsentPersonalization(false);
        u.setConsentPushPromos(false);
        u.setDeletedAt(LocalDateTime.now());
        u.setTokenVersion(u.getTokenVersion() + 1);
        users.save(u);
        sessionService.revokeAll(u.getId());
    }

    private long countAdmins() {
        return userRoles.findAll().stream().filter(r -> "ADMIN".equals(r.getRole().getId())
                && r.getUser().getDeletedAt() == null && r.getUser().isActive()).count();
    }

    private static String maskIp(String ip) {
        if (ip == null) return null;
        int i = ip.lastIndexOf('.');
        return i > 0 ? ip.substring(0, i) + ".•••" : ip;
    }
}
