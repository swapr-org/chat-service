package app.swapr.chat.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** A text message sent in a conversation. */
@Entity
@Table(name = "messages")
public class Message {

  @Id
  private UUID id;

  @Column(name = "conversation_id")
  private UUID conversationId;

  @Column(name = "sender_id")
  private UUID senderId;

  private String body;

  @Column(name = "created_at")
  private Instant createdAt;

  Message() {
  }

  /** Creates a message. */
  public Message(UUID id, UUID conversationId, UUID senderId, String body, Instant createdAt) {
    this.id = id;
    this.conversationId = conversationId;
    this.senderId = senderId;
    this.body = body;
    this.createdAt = createdAt;
  }

  /** Returns the ID. */
  public UUID id() {
    return id;
  }

  /** Returns the conversation it belongs to. */
  public UUID conversationId() {
    return conversationId;
  }

  /** Returns the sender. */
  public UUID senderId() {
    return senderId;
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
