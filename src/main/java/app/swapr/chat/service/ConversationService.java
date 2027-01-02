package app.swapr.chat.service;

import app.swapr.chat.dto.ConversationPage;
import app.swapr.chat.dto.ConversationResponse;
import app.swapr.chat.dto.MessageList;
import app.swapr.chat.dto.MessageResponse;
import app.swapr.chat.dto.SendMessageRequest;
import app.swapr.chat.dto.StartConversationRequest;
import app.swapr.chat.dto.StartedConversation;
import app.swapr.chat.dto.SystemMessageRequest;
import app.swapr.chat.exception.ConflictException;
import app.swapr.chat.exception.ListingServiceUnavailableException;
import app.swapr.chat.exception.NotFoundException;
import app.swapr.chat.exception.ValidationException;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;

/** Starts conversations and carries their messages between the two participants. */
public interface ConversationService {

  /** Starts a conversation about another user's available listing, or returns the one that exists. */
  StartedConversation start(UUID callerId, String bearerToken, StartConversationRequest request)
      throws ValidationException, ConflictException, ListingServiceUnavailableException,
      DataIntegrityViolationException;

  /** Returns a conversation the caller takes part in. */
  ConversationResponse get(UUID callerId, UUID id) throws NotFoundException;

  /** Returns a page of the caller's conversations, most recent activity first. */
  ConversationPage list(UUID callerId, String cursor, Integer limit) throws ValidationException;

  /** Returns a page of a conversation's messages, oldest first, after the given message when set. */
  MessageList messages(UUID callerId, UUID id, UUID after, Integer limit)
      throws NotFoundException, ValidationException;

  /** Sends a message from the caller. */
  MessageResponse send(UUID callerId, UUID id, SendMessageRequest request)
      throws NotFoundException, ValidationException;

  /** Posts a system message, creating the conversation first when the two users have none. */
  MessageResponse postSystemMessage(SystemMessageRequest request) throws ValidationException;

  /**
   * Deletes every conversation the user takes part in, with its messages. Works only under the {@code qa}
   * profile.
   */
  void deleteAllForUser(UUID userId) throws NotFoundException;
}
