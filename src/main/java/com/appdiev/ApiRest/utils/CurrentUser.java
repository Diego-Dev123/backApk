package com.appdiev.ApiRest.utils;

import com.appdiev.ApiRest.exceptions.ForbiddenException;
import com.appdiev.ApiRest.models.User;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

// usuario del JWT de la petición actual
public final class CurrentUser {

    private CurrentUser() {
    }

    public static User get() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof User user)) {
            throw new ForbiddenException("Sesión no válida");
        }
        return user;
    }

    public static Long id() {
        return get().getId();
    }

    public static boolean isAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    // id de la sesión (claim "sid") guardado por el filtro JWT; null en tokens viejos
    public static String sessionId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getCredentials() instanceof String sid ? sid : null;
    }
}
