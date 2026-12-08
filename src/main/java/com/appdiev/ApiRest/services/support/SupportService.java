package com.appdiev.ApiRest.services.support;

import com.appdiev.ApiRest.dto.support.SupportDtos;
import com.appdiev.ApiRest.exceptions.ForbiddenException;
import com.appdiev.ApiRest.models.Order;
import com.appdiev.ApiRest.models.SupportConversation;
import com.appdiev.ApiRest.models.SupportMessage;
import com.appdiev.ApiRest.models.User;
import com.appdiev.ApiRest.repositories.OrderRepository;
import com.appdiev.ApiRest.repositories.SupportConversationRepository;
import com.appdiev.ApiRest.repositories.SupportMessageRepository;
import com.appdiev.ApiRest.repositories.UserRepository;
import com.appdiev.ApiRest.services.PushNotificationService;
import com.appdiev.ApiRest.utils.CurrentUser;
import com.appdiev.ApiRest.utils.ImageStorage;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@Service
public class SupportService {

    private static final int PAGE = 40;
    private static final int MAX_BODY = 2000;

    private final SupportConversationRepository conversations;
    private final SupportMessageRepository messages;
    private final UserRepository users;
    private final OrderRepository orders;
    private final SupportSocketHub hub;
    private final PushNotificationService push;

    public SupportService(SupportConversationRepository conversations, SupportMessageRepository messages,
                          UserRepository users, OrderRepository orders, SupportSocketHub hub,
                          PushNotificationService push) {
        this.conversations = conversations;
        this.messages = messages;
        this.users = users;
        this.orders = orders;
        this.hub = hub;
        this.push = push;
        hub.setTypingListener(this::typing);
    }

    // la conversación del cliente en sesión (se crea la primera vez)
    @Transactional
    public SupportDtos.Conversation mine() {
        return toDto(ownConversation(CurrentUser.id()), false);
    }

    @Transactional(readOnly = true)
    public List<SupportDtos.Conversation> inbox() {
        return conversations.findActive().stream().map(c -> toDto(c, true)).toList();
    }

    @Transactional(readOnly = true)
    public List<SupportDtos.Message> history(Long conversationId, Long beforeId, Long afterId) {
        SupportConversation c = conversations.findById(conversationId)
                .orElseThrow(() -> new IllegalArgumentException("La conversación no existe"));
        checkAccess(c);
        if (afterId != null) {
            return messages.findByConversationIdAndIdGreaterThanOrderByIdAsc(conversationId, afterId).stream()
                    .map(this::toDto).toList();
        }
        List<SupportMessage> page = beforeId == null
                ? messages.findByConversationIdOrderByIdDesc(conversationId, PageRequest.of(0, PAGE))
                : messages.findByConversationIdAndIdLessThanOrderByIdDesc(conversationId, beforeId, PageRequest.of(0, PAGE));
        List<SupportDtos.Message> out = new ArrayList<>(page.stream().map(this::toDto).toList());
        Collections.reverse(out);
        return out;
    }

    @Transactional
    public SupportDtos.Message send(Long conversationId, SupportDtos.SendRequest request) {
        String body = request == null || request.body() == null ? "" : request.body().trim();
        if (body.isEmpty()) throw new IllegalArgumentException("El mensaje está vacío");
        if (body.length() > MAX_BODY) throw new IllegalArgumentException("El mensaje supera " + MAX_BODY + " caracteres");
        return store(conversationId, body, null, request.orderId());
    }

    @Transactional
    public SupportDtos.Message sendImage(Long conversationId, MultipartFile file, String caption) {
        String body = caption == null ? null : caption.trim();
        if (body != null && body.length() > MAX_BODY) throw new IllegalArgumentException("El texto es demasiado largo");
        String path = ImageStorage.save(file, "support");
        return store(conversationId, body == null || body.isEmpty() ? null : body, path, null);
    }

    private SupportDtos.Message store(Long conversationId, String body, String image, Long orderId) {
        User me = CurrentUser.get();
        boolean admin = CurrentUser.isAdmin();
        SupportConversation c = conversations.lockById(conversationId)
                .orElseThrow(() -> new IllegalArgumentException("La conversación no existe"));
        checkAccess(c);
        // un admin que también es cliente escribe como cliente en su propia conversación
        boolean fromAdmin = admin && !c.getUser().getId().equals(me.getId());
        if (orderId != null) {
            Order o = orders.findById(orderId).orElseThrow(() -> new IllegalArgumentException("El pedido no existe"));
            if (!o.getUser().getId().equals(c.getUser().getId())) throw new ForbiddenException("El pedido no es de este cliente");
        }
        SupportMessage m = new SupportMessage();
        m.setConversation(c);
        m.setSenderId(me.getId());
        m.setFromAdmin(fromAdmin);
        m.setBody(body);
        m.setImage(image);
        m.setOrderId(orderId);
        messages.save(m);
        touch(c, m, fromAdmin);
        deliver(c, m, me.getName());
        return toDto(m);
    }

    // aviso automático en el chat (devoluciones, reembolsos); no suma no leídos al admin
    @Transactional
    public void systemMessage(Long clientUserId, String body, Long orderId, Long returnId) {
        SupportConversation c = ownConversation(clientUserId);
        SupportMessage m = new SupportMessage();
        m.setConversation(c);
        m.setSenderId(null);
        m.setFromAdmin(true);
        m.setBody(body.length() > MAX_BODY ? body.substring(0, MAX_BODY) : body);
        m.setOrderId(orderId);
        m.setReturnId(returnId);
        messages.save(m);
        c.setLastMessage(preview(m));
        c.setLastMessageAt(m.getCreatedAt());
        c.setUnreadClient(c.getUnreadClient() + 1);
        afterCommit(() -> hub.toUser(clientUserId, new SupportDtos.Event("message", c.getId(), toDto(m), true)));
    }

    @Transactional
    public void markRead(Long conversationId) {
        SupportConversation c = conversations.lockById(conversationId)
                .orElseThrow(() -> new IllegalArgumentException("La conversación no existe"));
        checkAccess(c);
        boolean readerIsAdmin = CurrentUser.isAdmin() && !c.getUser().getId().equals(CurrentUser.id());
        // el lector marca los mensajes del otro lado
        messages.markRead(c.getId(), !readerIsAdmin, LocalDateTime.now());
        if (readerIsAdmin) c.setUnreadAdmin(0);
        else c.setUnreadClient(0);
        SupportDtos.Event event = new SupportDtos.Event("read", c.getId(), null, readerIsAdmin);
        Long clientId = c.getUser().getId();
        afterCommit(() -> {
            if (readerIsAdmin) hub.toUser(clientId, event);
            else hub.toAdmins(event, null);
        });
    }

    @Transactional(readOnly = true)
    public SupportDtos.Unread unread() {
        if (CurrentUser.isAdmin()) return new SupportDtos.Unread(conversations.totalUnreadAdmin());
        return new SupportDtos.Unread(conversations.findByUserId(CurrentUser.id()).map(SupportConversation::getUnreadClient).orElse(0));
    }

    private void typing(Long conversationId, Long userId, boolean admin) {
        conversations.findById(conversationId).ifPresent(c -> {
            boolean owner = c.getUser().getId().equals(userId);
            if (!owner && !admin) return;
            SupportDtos.Event e = new SupportDtos.Event("typing", conversationId, null, !owner);
            if (owner) hub.toAdmins(e, userId);
            else hub.toUser(c.getUser().getId(), e);
        });
    }

    SupportConversation ownConversation(Long userId) {
        return conversations.findByUserId(userId).orElseGet(() -> {
            SupportConversation c = new SupportConversation();
            c.setUser(users.getReferenceById(userId));
            return conversations.saveAndFlush(c);
        });
    }

    private void touch(SupportConversation c, SupportMessage m, boolean fromAdmin) {
        c.setLastMessage(preview(m));
        c.setLastMessageAt(m.getCreatedAt());
        if (fromAdmin) c.setUnreadClient(c.getUnreadClient() + 1);
        else c.setUnreadAdmin(c.getUnreadAdmin() + 1);
    }

    private void deliver(SupportConversation c, SupportMessage m, String senderName) {
        SupportDtos.Message dto = toDto(m);
        SupportDtos.Event event = new SupportDtos.Event("message", c.getId(), dto, m.isFromAdmin());
        Long clientId = c.getUser().getId();
        String clientToken = c.getUser().getNotificationToken();
        String text = preview(m);
        boolean fromAdmin = m.isFromAdmin();
        afterCommit(() -> {
            // el remitente también lo recibe en sus otros dispositivos
            hub.toUser(clientId, event);
            hub.toAdmins(event, null);
            // push solo si el destinatario no tiene el chat abierto
            Map<String, String> data = Map.of("type", "SUPPORT_MESSAGE", "conversation_id", String.valueOf(c.getId()),
                    "audience", fromAdmin ? "client" : "admin");
            if (fromAdmin && !hub.isOnline(clientId)) {
                push.send(List.of(clientToken == null ? "" : clientToken), "Soporte Dievapp", text, data);
            } else if (!fromAdmin && !hub.anyAdminOnline()) {
                push.send(users.findNotificationTokensByRole("ADMIN"), "Mensaje de " + senderName, text, data);
            }
        });
    }

    private void checkAccess(SupportConversation c) {
        if (!c.getUser().getId().equals(CurrentUser.id()) && !CurrentUser.isAdmin()) {
            throw new ForbiddenException("Esta conversación no te pertenece");
        }
    }

    private static String preview(SupportMessage m) {
        String t = m.getBody() != null && !m.getBody().isBlank() ? m.getBody() : "📷 Imagen";
        return t.length() > 120 ? t.substring(0, 117) + "…" : t;
    }

    private static void afterCommit(Runnable r) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    r.run();
                }
            });
        } else {
            r.run();
        }
    }

    private SupportDtos.Conversation toDto(SupportConversation c, boolean forAdmin) {
        User u = c.getUser();
        return new SupportDtos.Conversation(c.getId(), u.getId(),
                (u.getName() + " " + u.getLastname()).trim(),
                u.getImage() == null ? null : ImageStorage.publicUrl(u.getImage()),
                c.getLastMessage(), c.getLastMessageAt(),
                forAdmin ? c.getUnreadAdmin() : c.getUnreadClient(),
                forAdmin ? hub.isOnline(u.getId()) : hub.anyAdminOnline());
    }

    private SupportDtos.Message toDto(SupportMessage m) {
        return new SupportDtos.Message(m.getId(), m.getConversation().getId(), m.getSenderId(), m.isFromAdmin(),
                m.getSenderId() == null, m.getBody(), ImageStorage.publicUrl(m.getImage()), m.getOrderId(),
                m.getReturnId(), m.getReadAt(), m.getCreatedAt());
    }
}
