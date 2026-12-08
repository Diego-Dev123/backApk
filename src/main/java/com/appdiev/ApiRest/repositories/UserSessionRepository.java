package com.appdiev.ApiRest.repositories;

import com.appdiev.ApiRest.models.UserSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.List;

public interface UserSessionRepository extends JpaRepository<UserSession, String> {

    @Query("SELECT s FROM UserSession s WHERE s.userId = :userId AND s.revokedAt IS NULL AND (s.expiresAt IS NULL OR s.expiresAt > :now) ORDER BY s.lastSeenAt DESC")
    List<UserSession> live(Long userId, LocalDateTime now);

    @Modifying
    @Query("UPDATE UserSession s SET s.revokedAt = :now WHERE s.userId = :userId AND s.revokedAt IS NULL AND s.id <> :keep")
    int revokeOthers(Long userId, String keep, LocalDateTime now);

    @Modifying
    @Query("UPDATE UserSession s SET s.revokedAt = :now WHERE s.userId = :userId AND s.revokedAt IS NULL")
    int revokeAll(Long userId, LocalDateTime now);

    @Modifying
    @Query("UPDATE UserSession s SET s.lastSeenAt = :now WHERE s.id = :id")
    int touch(String id, LocalDateTime now);
}
