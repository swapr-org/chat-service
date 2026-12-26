package app.swapr.chat.repository;

import app.swapr.chat.model.Conversation;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Stores conversations. */
public interface ConversationRepository extends JpaRepository<Conversation, UUID> {

  /** Returns the conversation a user started about a listing. */
  Optional<Conversation> findByListingIdAndInterestedUserId(UUID listingId, UUID interestedUserId);

  /** Returns a conversation, locking its row until the transaction ends. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select c from Conversation c where c.id = :id")
  Optional<Conversation> findByIdForUpdate(@Param("id") UUID id);

  /** Stores a conversation unless one already exists for the listing and interested user. */
  @Modifying
  @Query(value = "insert into conversations "
      + "(id, listing_id, owner_id, interested_user_id, created_at, last_activity_at) "
      + "values (:id, :listingId, :ownerId, :interestedUserId, :now, :now) "
      + "on conflict (listing_id, interested_user_id) do nothing", nativeQuery = true)
  void insertIfAbsent(@Param("id") UUID id, @Param("listingId") UUID listingId, @Param("ownerId") UUID ownerId,
      @Param("interestedUserId") UUID interestedUserId, @Param("now") Instant now);

  /** Returns the conversation a user started about a listing, locking its row until the transaction ends. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select c from Conversation c where c.listingId = :listingId and c.interestedUserId = :interestedUserId")
  Optional<Conversation> findByListingAndInterestedUserForUpdate(@Param("listingId") UUID listingId,
      @Param("interestedUserId") UUID interestedUserId);

  /** Returns the user's most recently active conversations. */
  @Query("select c from Conversation c where c.ownerId = :userId or c.interestedUserId = :userId "
      + "order by c.lastActivityAt desc, c.id desc")
  List<Conversation> firstPage(@Param("userId") UUID userId, Pageable page);

  /** Returns the user's conversations that come after the given position in newest-first order. */
  @Query("select c from Conversation c where (c.ownerId = :userId or c.interestedUserId = :userId) "
      + "and (c.lastActivityAt < :lastActivityAt or (c.lastActivityAt = :lastActivityAt and c.id < :id)) "
      + "order by c.lastActivityAt desc, c.id desc")
  List<Conversation> pageAfter(@Param("userId") UUID userId, @Param("lastActivityAt") Instant lastActivityAt,
      @Param("id") UUID id, Pageable page);

  /** Deletes every conversation the user takes part in, together with its messages. */
  @Modifying
  @Query("delete from Conversation c where c.ownerId = :userId or c.interestedUserId = :userId")
  void deleteAllForUser(@Param("userId") UUID userId);
}
