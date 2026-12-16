package app.swapr.chat.dto;

import java.util.UUID;

/** The listing a user wants to talk about. */
public record StartConversationRequest(UUID listingId) {
}
