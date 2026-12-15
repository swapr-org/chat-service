package app.swapr.chat.dto;

import java.util.List;

/** One page of a user's conversations; {@code nextCursor} is null on the last page. */
public record ConversationPage(List<ConversationResponse> items, String nextCursor) {
}
