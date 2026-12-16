package app.swapr.chat.dto;

import java.util.List;

/** Messages of a conversation, oldest first. */
public record MessageList(List<MessageResponse> items) {
}
