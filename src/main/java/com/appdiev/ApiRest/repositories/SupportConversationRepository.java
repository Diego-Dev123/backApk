package com.appdiev.ApiRest.repositories;

import com.appdiev.ApiRest.models.SupportConversation;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface SupportConversationRepository extends JpaRepository<SupportConversation, Long> {

    @EntityGraph(attributePaths = "user")
    Optional<SupportConversation> findByUserId(Long userId);

    @EntityGraph(attributePaths = "user")
    @Query("SELECT c FROM SupportConversation c WHERE c.lastMessageAt IS NOT NULL ORDER BY c.unreadAdmin DESC, c.lastMessageAt DESC")
    List<SupportConversation> findActive();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths = "user")
    @Query("SELECT c FROM SupportConversation c WHERE c.id = :id")
    Optional<SupportConversation> lockById(Long id);

    @Query("SELECT COALESCE(SUM(c.unreadAdmin), 0) FROM SupportConversation c")
    long totalUnreadAdmin();
}
