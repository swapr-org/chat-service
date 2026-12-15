package app.swapr.chat.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** A chat between a listing's owner and one interested user. */
@Entity
@Table(name = "conversations")
public class Conversation {

  @Id
  private UUID id;

  @Column(name = "listing_id")
  private UUID listingId;

  @Column(name = "owner_id")
  private UUID ownerId;

  @Column(name = "interested_user_id")
  private UUID interestedUserId;

  @Column(name = "created_at")
  private Instant createdAt;

  @Column(name = "last_activity_at")
  private Instant lastActivityAt;

  Conversation() {
  }

  /** Creates a conversation whose activity time starts at its creation time. */
  public Conversation(UUID id, UUID listingId, UUID ownerId, UUID interestedUserId, Instant now) {
    this.id = id;
    this.listingId = listingId;
    this.ownerId = ownerId;
    this.interestedUserId = interestedUserId;
    this.createdAt = now;
    this.lastActivityAt = now;
  }

  /** Moves the activity time to {@code at}. */
  public void recordActivity(Instant at) {
    this.lastActivityAt = at;
  }

  /** Returns whether the user is the owner or the interested user. */
  public boolean hasParticipant(UUID userId) {
    return ownerId.equals(userId) || interestedUserId.equals(userId);
  }

  /** Returns the ID. */
  public UUID id() {
    return id;
  }

  /** Returns the listing the conversation is about. */
  public UUID listingId() {
    return listingId;
  }

  /** Returns the listing's owner. */
  public UUID ownerId() {
    return ownerId;
  }

  /** Returns the user who asked about the listing. */
  public UUID interestedUserId() {
    return interestedUserId;
  }

  /** Returns when the conversation started. */
  public Instant createdAt() {
    return createdAt;
  }

  /** Returns when the conversation last had a message or started. */
  public Instant lastActivityAt() {
    return lastActivityAt;
  }
}
