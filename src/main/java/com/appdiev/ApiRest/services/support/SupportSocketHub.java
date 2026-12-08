package com.appdiev.ApiRest.services.support;

import com.appdiev.ApiRest.models.User;
import com.appdiev.ApiRest.repositories.RoleRepository;
import com.appdiev.ApiRest.repositories.UserRepository;
import com.appdiev.ApiRest.services.SessionService;
import com.appdiev.ApiRest.utils.JwtUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

// conexiones abiertas del chat: entrega en tiempo real lo que ya se guardó por REST
@Component
public class SupportSocketHub extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(SupportSocketHub.class);

    private final JwtUtil jwtUtil;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final SessionService sessionService;
    private final ObjectMapper json = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private final Map<Long, Set<WebSocketSession>> byUser = new ConcurrentHashMap<>();
    private final Set<Long> admins = ConcurrentHashMap.newKeySet();

    public SupportSocketHub(JwtUtil jwtUtil, UserRepository userRepository, RoleRepository roleRepository,
                            SessionService sessionService) {
        this.jwtUtil = jwtUtil;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.sessionService = sessionService;
    }

    public HandshakeInterceptor handshake() {
        return new HandshakeInterceptor() {
            @Override
            public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                           WebSocketHandler wsHandler, Map<String, Object> attributes) {
                String token = UriComponentsBuilder.fromUri(request.getURI()).build().getQueryParams().getFirst("token");
                if (token == null) {
                    String header = request.getHeaders().getFirst("Authorization");
                    if (header != null && header.startsWith("Bearer ")) token = header.substring(7);
                }
                if (token == null) return false;
                token = token.replaceFirst("^Bearer\\s+", "");
                try {
                    User user = userRepository.findByEmail(jwtUtil.extractUsername(token)).orElse(null);
                    if (user == null || !jwtUtil.isTokenValid(token, user) || !user.isActive() || user.getDeletedAt() != null
                            || jwtUtil.tokenVersion(token) != user.getTokenVersion()) return false;
                    String sid = jwtUtil.sessionId(token);
                    if (sid != null && !sessionService.isLive(sid, user.getId())) return false;
                    boolean admin = roleRepository.findAllByUsersHasRoles_User_Id(user.getId()).stream()
                            .anyMatch(r -> "ADMIN".equals(r.getId()));
                    attributes.put("userId", user.getId());
                    attributes.put("admin", admin);
                    return true;
                } catch (RuntimeException e) {
                    return false;
                }
            }

            @Override
            public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                       WebSocketHandler wsHandler, Exception exception) {
            }
        };
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        Long userId = (Long) session.getAttributes().get("userId");
        WebSocketSession safe = new ConcurrentWebSocketSessionDecorator(session, 5_000, 256 * 1024);
        session.getAttributes().put("safe", safe);
        byUser.computeIfAbsent(userId, k -> ConcurrentHashMap.newKeySet()).add(safe);
        if (Boolean.TRUE.equals(session.getAttributes().get("admin"))) admins.add(userId);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        Long userId = (Long) session.getAttributes().get("userId");
        Object safe = session.getAttributes().get("safe");
        Set<WebSocketSession> set = byUser.get(userId);
        if (set != null) {
            set.remove(safe);
            if (set.isEmpty()) {
                byUser.remove(userId);
                admins.remove(userId);
            }
        }
    }

    // el cliente solo envía "ping" o "typing"; los mensajes van por REST (quedan guardados)
    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        String payload = message.getPayload();
        if (payload.length() > 512) return;
        try {
            Map<?, ?> in = json.readValue(payload, Map.class);
            if (!"typing".equals(in.get("type")) || !(in.get("conversation_id") instanceof Number conv)) return;
            Long userId = (Long) session.getAttributes().get("userId");
            boolean admin = Boolean.TRUE.equals(session.getAttributes().get("admin"));
            typingListener.onTyping(conv.longValue(), userId, admin);
        } catch (Exception ignored) {
            // mensaje mal formado: se ignora
        }
    }

    // lo registra SupportService (evita dependencia circular)
    public interface TypingListener {
        void onTyping(Long conversationId, Long userId, boolean admin);
    }

    private volatile TypingListener typingListener = (c, u, a) -> {
    };

    public void setTypingListener(TypingListener listener) {
        this.typingListener = listener;
    }

    public boolean isOnline(Long userId) {
        return byUser.containsKey(userId);
    }

    public boolean anyAdminOnline() {
        return !admins.isEmpty();
    }

    public void toUser(Long userId, Object event) {
        Set<WebSocketSession> set = byUser.get(userId);
        if (set == null) return;
        String text = write(event);
        if (text == null) return;
        for (WebSocketSession s : set) send(s, text);
    }

    public void toAdmins(Object event, Long exceptUserId) {
        String text = write(event);
        if (text == null) return;
        for (Long admin : admins) {
            if (admin.equals(exceptUserId)) continue;
            Set<WebSocketSession> set = byUser.get(admin);
            if (set != null) for (WebSocketSession s : set) send(s, text);
        }
    }

    private void send(WebSocketSession s, String text) {
        try {
            if (s.isOpen()) s.sendMessage(new TextMessage(text));
        } catch (Exception e) {
            log.debug("WS no entregado: {}", e.getMessage());
        }
    }

    private String write(Object event) {
        try {
            return json.writeValueAsString(event);
        } catch (Exception e) {
            log.warn("No se pudo serializar evento WS: {}", e.getMessage());
            return null;
        }
    }
}
