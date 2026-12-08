package com.appdiev.ApiRest.services;

import com.appdiev.ApiRest.models.User;
import com.appdiev.ApiRest.models.UserSession;
import com.appdiev.ApiRest.repositories.UserSessionRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

// sesiones por dispositivo: se listan en el centro de privacidad y se pueden cerrar a distancia
@Service
public class SessionService {

    private static final long CACHE_MS = 60_000;
    private static final long TOUCH_MS = 5 * 60_000;

    private final UserSessionRepository repository;
    // sid -> [userId, verificado en (ms), último touch (ms)]; se borra al revocar
    private final Map<String, long[]> cache = new ConcurrentHashMap<>();

    public SessionService(UserSessionRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public String open(User user, HttpServletRequest request) {
        UserSession s = new UserSession();
        s.setId(UUID.randomUUID().toString());
        s.setUserId(user.getId());
        s.setDevice(clip(request == null ? null : request.getHeader("X-Device-Name"), 120, "Dispositivo desconocido"));
        s.setIp(clip(request == null ? null : clientIp(request), 60, null));
        s.setExpiresAt(LocalDateTime.now().plusHours(24));
        repository.save(s);
        return s.getId();
    }

    // true si la sesión sigue abierta y es del usuario
    @Transactional
    public boolean isLive(String sid, Long userId) {
        long now = System.currentTimeMillis();
        long[] c = cache.get(sid);
        if (c != null && c[0] == userId && now - c[1] < CACHE_MS) {
            if (now - c[2] > TOUCH_MS) {
                c[2] = now;
                repository.touch(sid, LocalDateTime.now());
            }
            return true;
        }
        UserSession s = repository.findById(sid).orElse(null);
        if (s == null || !s.getUserId().equals(userId) || !s.isLive()) {
            cache.remove(sid);
            return false;
        }
        cache.put(sid, new long[]{userId, now, now});
        repository.touch(sid, LocalDateTime.now());
        return true;
    }

    @Transactional
    public void revoke(String sid) {
        repository.findById(sid).ifPresent(s -> {
            if (s.getRevokedAt() == null) s.setRevokedAt(LocalDateTime.now());
        });
        cache.remove(sid);
    }

    @Transactional
    public int revokeOthers(Long userId, String keep) {
        cache.entrySet().removeIf(e -> e.getValue()[0] == userId && !e.getKey().equals(keep));
        return repository.revokeOthers(userId, keep == null ? "" : keep, LocalDateTime.now());
    }

    @Transactional
    public void revokeAll(Long userId) {
        cache.entrySet().removeIf(e -> e.getValue()[0] == userId);
        repository.revokeAll(userId, LocalDateTime.now());
    }

    private static String clientIp(HttpServletRequest r) {
        String fwd = r.getHeader("X-Forwarded-For");
        return fwd != null && !fwd.isBlank() ? fwd.split(",")[0].trim() : r.getRemoteAddr();
    }

    private static String clip(String v, int max, String fallback) {
        if (v == null || v.isBlank()) return fallback;
        String t = v.trim().replaceAll("\\p{Cntrl}", "");
        return t.length() > max ? t.substring(0, max) : t;
    }

    public static String ipOf(HttpServletRequest r) {
        return r == null ? null : clip(clientIp(r), 60, null);
    }
}
