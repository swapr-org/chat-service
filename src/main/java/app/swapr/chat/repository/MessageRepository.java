package app.swapr.chat.repository;

import app.swapr.chat.model.Message;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Stores messages. */
public interface MessageRepository extends JpaRepository<Message, UUID> {

  /** Returns the oldest messages of a conversation. */
  @Query("select m from Message m where m.conversationId = :conversationId order by m.createdAt, m.id")
  List<Message> firstPage(@Param("conversationId") UUID conversationId, Pageable page);

  /** Returns the messages of a conversation strictly after the given position, oldest first. */
  @Query("select m from Message m where m.conversationId = :conversationId "
      + "and (m.createdAt > :createdAt or (m.createdAt = :createdAt and m.id > :id)) "
      + "order by m.createdAt, m.id")
  List<Message> pageAfter(@Param("conversationId") UUID conversationId, @Param("createdAt") Instant createdAt,
      @Param("id") UUID id, Pageable page);

  /** Returns the latest message of each of the given conversations that has any. */
  @Query("select m from Message m where m.conversationId in :conversationIds and m.id = ("
      + "select m2.id from Message m2 where m2.conversationId = m.conversationId "
      + "order by m2.createdAt desc, m2.id desc limit 1)")
  List<Message> latestOfEach(@Param("conversationIds") Collection<UUID> conversationIds);
}
