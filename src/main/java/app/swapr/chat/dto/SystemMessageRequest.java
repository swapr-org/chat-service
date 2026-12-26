package app.swapr.chat.dto;

import java.util.UUID;

/** A message about an offer, posted by another service into a conversation between two users. */
public record SystemMessageRequest(UUID listingId, UUID ownerId, UUID interestedUserId, UUID offerId,
    String body) {
}
