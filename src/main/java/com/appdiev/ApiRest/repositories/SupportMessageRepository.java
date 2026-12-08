package com.appdiev.ApiRest.repositories;

import com.appdiev.ApiRest.models.SupportMessage;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.List;

public interface SupportMessageRepository extends JpaRepository<SupportMessage, Long> {

    // dueño de la conversación donde se envió la imagen (ruta guardada tal cual: /uploads/support/...)
    @Query("SELECT m.conversation.user.id FROM SupportMessage m WHERE m.image = :image")
    List<Long> findOwnerIdsByImage(@org.springframework.data.repository.query.Param("image") String image);

    List<SupportMessage> findByConversationIdOrderByIdDesc(Long conversationId, Pageable page);

    List<SupportMessage> findByConversationIdAndIdLessThanOrderByIdDesc(Long conversationId, Long beforeId, Pageable page);

    List<SupportMessage> findByConversationIdAndIdGreaterThanOrderByIdAsc(Long conversationId, Long afterId);

    // marca como leídos los mensajes del otro lado
    @Modifying
    @Query("UPDATE SupportMessage m SET m.readAt = :now WHERE m.conversation.id = :conversationId AND m.readAt IS NULL AND m.fromAdmin = :fromAdmin")
    int markRead(Long conversationId, boolean fromAdmin, LocalDateTime now);

    List<SupportMessage> findByConversationUserIdOrderByIdAsc(Long userId);
}
