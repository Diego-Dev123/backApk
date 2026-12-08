package com.appdiev.ApiRest.dto.support;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;

public final class SupportDtos {

    private SupportDtos() {
    }

    public record Message(
            Long id,
            @JsonProperty("conversation_id") Long conversationId,
            @JsonProperty("sender_id") Long senderId,
            @JsonProperty("from_admin") boolean fromAdmin,
            boolean system,
            String body,
            String image,
            @JsonProperty("order_id") Long orderId,
            @JsonProperty("return_id") Long returnId,
            @JsonProperty("read_at") LocalDateTime readAt,
            @JsonProperty("created_at") LocalDateTime createdAt) {
    }

    public record Conversation(
            Long id,
            @JsonProperty("user_id") Long userId,
            @JsonProperty("user_name") String userName,
            @JsonProperty("user_image") String userImage,
            @JsonProperty("last_message") String lastMessage,
            @JsonProperty("last_message_at") LocalDateTime lastMessageAt,
            int unread,
            boolean online) {
    }

    public record SendRequest(String body, @JsonProperty("order_id") Long orderId) {
    }

    // evento por WebSocket: message, read, typing
    public record Event(String type, @JsonProperty("conversation_id") Long conversationId, Message message,
                        @JsonProperty("from_admin") Boolean fromAdmin) {
    }

    public record Unread(long count) {
    }
}
