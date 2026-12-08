package com.appdiev.ApiRest.services.admin;

import com.appdiev.ApiRest.exceptions.ConflictException;
import com.appdiev.ApiRest.models.Role;
import com.appdiev.ApiRest.models.User;
import com.appdiev.ApiRest.models.UserHasRoles;
import com.appdiev.ApiRest.repositories.RoleRepository;
import com.appdiev.ApiRest.repositories.UserRepository;
import com.appdiev.ApiRest.services.AdminUserService;
import com.appdiev.ApiRest.services.AuditService;
import com.appdiev.ApiRest.services.OrderService;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AdminUserServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final RoleRepository roles = mock(RoleRepository.class);
    private final AuditService audit = mock(AuditService.class);
    private final OrderService orders = mock(OrderService.class);
    private final AdminUserService service = new AdminUserService(users, roles, audit, orders);

    private User user(long id, String... roleIds) {
        User u = new User();
        u.setId(id);
        u.setEmail("u" + id + "@x.co");
        u.setName("U");
        u.setLastname("X");
        u.setCreatedAT(LocalDateTime.now());
        for (String r : roleIds) {
            Role role = new Role();
            role.setId(r);
            u.getUserHasRoles().add(new UserHasRoles(u, role));
        }
        return u;
    }

    // la tienda nunca se queda sin administrador activo
    @Test
    void noRevocaAlUltimoAdmin() {
        User admin = user(1, "ADMIN", "CLIENT");
        when(users.findById(1L)).thenReturn(Optional.of(admin));
        when(users.findAll()).thenReturn(List.of(admin, user(2, "CLIENT")));
        assertThrows(ConflictException.class, () -> service.revoke(1L));
        assertTrue(admin.getUserHasRoles().stream().anyMatch(r -> "ADMIN".equals(r.getRole().getId())));
    }

    // revocar invalida las sesiones (sube la versión del token) y conserva el rol cliente
    @Test
    void revocarInvalidaSesiones() {
        User a = user(1, "ADMIN");
        User b = user(2, "ADMIN", "CLIENT");
        when(users.findById(1L)).thenReturn(Optional.of(a));
        when(users.findAll()).thenReturn(List.of(a, b));
        Role client = new Role();
        client.setId("CLIENT");
        when(roles.findById("CLIENT")).thenReturn(Optional.of(client));
        when(users.save(any())).thenAnswer(i -> i.getArgument(0));
        var r = service.revoke(1L);
        assertEquals(List.of("CLIENT"), r.roles());
        assertEquals(1, a.getTokenVersion());
    }
}
