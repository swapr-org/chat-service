package app.swapr.chat.dto;

/** The outcome of starting a conversation: the conversation, and whether this call created it. */
public record StartedConversation(ConversationResponse conversation, boolean created) {
}
