package app.swapr.chat.dto;

import app.swapr.chat.model.Conversation;
import app.swapr.chat.model.Message;
import java.time.Instant;
import java.util.UUID;

/** A conversation with its latest message, which is null before the first message. */
public record ConversationResponse(UUID id, UUID listingId, UUID ownerId, UUID interestedUserId,
    Instant createdAt, Instant lastActivityAt, MessageResponse latestMessage) {

  /** Builds the response for a conversation and its latest message, or null when it has none. */
  public static ConversationResponse from(Conversation conversation, Message latest) {
    return new ConversationResponse(conversation.id(), conversation.listingId(), conversation.ownerId(),
        conversation.interestedUserId(), conversation.createdAt(), conversation.lastActivityAt(),
        latest == null ? null : MessageResponse.from(latest));
  }
}
