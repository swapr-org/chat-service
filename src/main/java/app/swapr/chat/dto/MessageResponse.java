package app.swapr.chat.dto;

import app.swapr.chat.model.Message;
import java.time.Instant;
import java.util.UUID;

/** A message as returned to its conversation's participants. */
public record MessageResponse(UUID id, UUID conversationId, UUID senderId, String body, Instant createdAt) {

  /** Builds the response for a message. */
  public static MessageResponse from(Message message) {
    return new MessageResponse(message.id(), message.conversationId(), message.senderId(), message.body(),
        message.createdAt());
  }
}
