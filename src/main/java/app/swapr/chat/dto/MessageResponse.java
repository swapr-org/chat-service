package app.swapr.chat.dto;

import app.swapr.chat.model.Message;
import app.swapr.chat.model.MessageType;
import java.time.Instant;
import java.util.UUID;

/** A message as returned to its conversation's participants. */
public record MessageResponse(UUID id, UUID conversationId, MessageType type, UUID senderId, UUID offerId,
    String body, Instant createdAt) {

  /** Builds the response for a message. */
  public static MessageResponse from(Message message) {
    return new MessageResponse(message.id(), message.conversationId(), message.type(), message.senderId(),
        message.offerId(), message.body(), message.createdAt());
  }
}
