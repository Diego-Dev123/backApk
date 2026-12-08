package com.appdiev.ApiRest.services;

import com.appdiev.ApiRest.config.APIConfig;
import com.appdiev.ApiRest.dto.admin.AdminUserResponse;
import com.appdiev.ApiRest.exceptions.ConflictException;
import com.appdiev.ApiRest.models.Role;
import com.appdiev.ApiRest.models.User;
import com.appdiev.ApiRest.models.UserHasRoles;
import com.appdiev.ApiRest.repositories.RoleRepository;
import com.appdiev.ApiRest.repositories.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

// gestión de usuarios (solo ADMIN): activar, desactivar, promover y revocar
@Service
@RequiredArgsConstructor
public class AdminUserService {

    private static final String ADMIN = "ADMIN", CLIENT = "CLIENT";

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final AuditService audit;
    private final OrderService orderService;

    @Transactional(readOnly = true)
    public List<AdminUserResponse> list(String query, String role, Boolean active) {
        String q = query == null ? "" : query.trim().toLowerCase();
        return userRepository.findAll().stream()
                .filter(u -> u.getDeletedAt() == null)
                .filter(u -> q.isEmpty() || (u.getName() + " " + u.getLastname() + " " + u.getEmail() + " " + u.getPhone())
                        .toLowerCase().contains(q))
                .filter(u -> active == null || u.isActive() == active)
                .filter(u -> role == null || role.isBlank() || roles(u).contains(role.toUpperCase()))
                .sorted(Comparator.comparing(User::getCreatedAT).reversed())
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public AdminUserResponse setActive(Long id, boolean active) {
        User user = find(id);
        if (user.isActive() == active) return toResponse(user);
        if (!active) {
            if (user.getId().equals(orderService.currentUser().getId())) {
                throw new IllegalArgumentException("No puedes desactivar tu propia cuenta");
            }
            protectLastAdmin(user);
        }
        Map<String, Object> before = Map.of("active", user.isActive());
        user.setActive(active);
        // desactivar cierra sus sesiones en todos los celulares
        if (!active) {
            user.setTokenVersion(user.getTokenVersion() + 1);
            user.setNotificationToken(null);
        }
        audit.record(active ? "ACTIVATE" : "DEACTIVATE", "USER", user.getId(), before, Map.of("active", active));
        return toResponse(userRepository.save(user));
    }

    @Transactional
    public AdminUserResponse promote(Long id) {
        User user = find(id);
        if (!user.isActive()) throw new IllegalArgumentException("Activa la cuenta antes de darle permisos");
        if (roles(user).contains(ADMIN)) return toResponse(user);
        Role admin = roleRepository.findById(ADMIN).orElseThrow(() -> new IllegalStateException("No existe el rol ADMIN"));
        List<String> before = roles(user);
        user.getUserHasRoles().add(new UserHasRoles(user, admin));
        user.setTokenVersion(user.getTokenVersion() + 1);
        audit.record("ROLE", "USER", user.getId(), Map.of("roles", before), Map.of("roles", roles(user)));
        return toResponse(userRepository.save(user));
    }

    @Transactional
    public AdminUserResponse revoke(Long id) {
        User user = find(id);
        if (!roles(user).contains(ADMIN)) return toResponse(user);
        protectLastAdmin(user);
        List<String> before = roles(user);
        user.getUserHasRoles().removeIf(r -> ADMIN.equals(r.getRole().getId()));
        // siempre conserva el rol de cliente
        if (!roles(user).contains(CLIENT)) {
            roleRepository.findById(CLIENT).ifPresent(c -> user.getUserHasRoles().add(new UserHasRoles(user, c)));
        }
        user.setTokenVersion(user.getTokenVersion() + 1);
        audit.record("ROLE", "USER", user.getId(), Map.of("roles", before), Map.of("roles", roles(user)));
        return toResponse(userRepository.save(user));
    }

    // nunca se queda la tienda sin un administrador activo
    private void protectLastAdmin(User target) {
        if (!target.isActive() || !roles(target).contains(ADMIN)) return;
        long activeAdmins = userRepository.findAll().stream()
                .filter(u -> u.isActive() && u.getDeletedAt() == null && roles(u).contains(ADMIN)).count();
        if (activeAdmins <= 1) throw new ConflictException("Es el último administrador activo");
    }

    private User find(Long id) {
        return userRepository.findById(id).filter(u -> u.getDeletedAt() == null)
                .orElseThrow(() -> new IllegalArgumentException("El usuario no existe"));
    }

    private static List<String> roles(User u) {
        return u.getUserHasRoles().stream().map(r -> r.getRole().getId()).sorted().toList();
    }

    private AdminUserResponse toResponse(User u) {
        String image = u.getImage() == null ? null
                : (u.getImage().startsWith("http") ? u.getImage() : APIConfig.BASE_URL + u.getImage().replaceFirst("^/+", ""));
        return new AdminUserResponse(u.getId(), u.getName(), u.getLastname(), u.getEmail(), u.getPhone(), image,
                u.isActive(), roles(u), u.getCreatedAT(), u.getLastLoginAt());
    }
}
