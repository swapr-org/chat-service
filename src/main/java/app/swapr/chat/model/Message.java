package app.swapr.chat.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** A text message in a conversation, from a participant or about an offer. */
@Entity
@Table(name = "messages")
public class Message {

  @Id
  private UUID id;

  @Column(name = "conversation_id")
  private UUID conversationId;

  @Enumerated(EnumType.STRING)
  private MessageType type;

  @Column(name = "sender_id")
  private UUID senderId;

  @Column(name = "offer_id")
  private UUID offerId;

  private String body;

  @Column(name = "created_at")
  private Instant createdAt;

  Message() {
  }

  /** Creates a message a participant wrote. */
  public Message(UUID id, UUID conversationId, UUID senderId, String body, Instant createdAt) {
    this(id, conversationId, MessageType.USER, senderId, null, body, createdAt);
  }

  private Message(UUID id, UUID conversationId, MessageType type, UUID senderId, UUID offerId, String body,
      Instant createdAt) {
    this.id = id;
    this.conversationId = conversationId;
    this.type = type;
    this.senderId = senderId;
    this.offerId = offerId;
    this.body = body;
    this.createdAt = createdAt;
  }

  /** Creates a system message about an offer. */
  public static Message system(UUID id, UUID conversationId, UUID offerId, String body, Instant createdAt) {
    return new Message(id, conversationId, MessageType.SYSTEM, null, offerId, body, createdAt);
  }

  /** Returns the ID. */
  public UUID id() {
    return id;
  }

  /** Returns the conversation it belongs to. */
  public UUID conversationId() {
    return conversationId;
  }

  /** Returns who wrote it. */
  public MessageType type() {
    return type;
  }

  /** Returns the sender, or null for a system message. */
  public UUID senderId() {
    return senderId;
  }

  /** Returns the offer a system message is about, or null for a user message. */
  public UUID offerId() {
    return offerId;
  }

  /** Returns the text as sent. */
  public String body() {
    return body;
  }

  /** Returns when it was sent. */
  public Instant createdAt() {
    return createdAt;
  }
}
