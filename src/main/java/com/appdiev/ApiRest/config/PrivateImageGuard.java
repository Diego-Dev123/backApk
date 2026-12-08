package com.appdiev.ApiRest.config;

import com.appdiev.ApiRest.repositories.ReturnRequestRepository;
import com.appdiev.ApiRest.repositories.SupportMessageRepository;
import com.appdiev.ApiRest.utils.CurrentUser;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Permiso de lectura de imágenes privadas (originales y miniaturas): una imagen del chat de soporte la ven
 * el cliente dueño de la conversación y los administradores; una evidencia de devolución, el cliente que
 * la creó y los administradores. Se busca por la ruta exacta guardada en la BD, no por el nombre de carpeta.
 */
@Component
public class PrivateImageGuard {

    private final SupportMessageRepository supportMessages;
    private final ReturnRequestRepository returns;

    public PrivateImageGuard(SupportMessageRepository supportMessages, ReturnRequestRepository returns) {
        this.supportMessages = supportMessages;
        this.returns = returns;
    }

    /** @param relative ruta relativa a uploads/, p. ej. "support/uuid.png" o "returns/7/uuid.webp" */
    public boolean canRead(String relative) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof com.appdiev.ApiRest.models.User)) {
            return false;
        }
        String clean = relative.replace("\\", "/").replaceFirst("^/+", "");
        if (clean.contains("..")) return false;
        String stored = "/uploads/" + clean;
        List<Long> owners;
        if (clean.startsWith("support/")) owners = supportMessages.findOwnerIdsByImage(stored);
        else if (clean.startsWith("returns/")) owners = returns.findOwnerIdsByEvidence(stored);
        else return true;
        if (owners.isEmpty()) return false;
        return CurrentUser.isAdmin() || owners.contains(CurrentUser.id());
    }
}
