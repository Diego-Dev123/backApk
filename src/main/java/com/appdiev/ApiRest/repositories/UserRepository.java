package com.appdiev.ApiRest.repositories;

import com.appdiev.ApiRest.models.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User,Long> {
    boolean existsByEmail(String email);
    //para consultar el email
    Optional<User> findByEmail(String email);

    // tokens push de los usuarios con un rol (p. ej. ADMIN)
    @Query("SELECT DISTINCT u.notificationToken FROM User u JOIN u.UserHasRoles uhr " +
            "WHERE uhr.role.id = :roleId AND u.notificationToken IS NOT NULL AND u.notificationToken <> ''")
    List<String> findNotificationTokensByRole(String roleId);

    // un celular = un token: se le quita a cualquier otra cuenta que lo tuviera
    @Modifying
    @Transactional
    @Query("UPDATE User u SET u.notificationToken = null WHERE u.notificationToken = :token AND u.id <> :userId")
    int releaseTokenFromOthers(String token, Long userId);

    @Modifying
    @Transactional
    @Query("UPDATE User u SET u.notificationToken = :token WHERE u.id = :userId")
    int saveToken(Long userId, String token);

    // token vencido o de una app desinstalada
    @Modifying
    @Transactional
    @Query("UPDATE User u SET u.notificationToken = null WHERE u.notificationToken = :token")
    int clearToken(String token);

    @Modifying
    @Transactional
    @Query("UPDATE User u SET u.notificationToken = null WHERE u.id = :userId AND u.notificationToken = :token")
    int clearTokenOfUser(Long userId, String token);
}
