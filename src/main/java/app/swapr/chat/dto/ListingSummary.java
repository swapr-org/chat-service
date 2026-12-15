package app.swapr.chat.dto;

import java.util.UUID;

/** The listing fields chat-service reads; {@code status} is absent in listing-service's public view. */
public record ListingSummary(UUID ownerId, String status) {
}
