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
import app.swapr.chat.exception.FieldError;
import app.swapr.chat.exception.ListingServiceUnavailableException;
import app.swapr.chat.exception.NotFoundException;
import app.swapr.chat.exception.ValidationException;
import app.swapr.chat.model.Conversation;
import app.swapr.chat.model.Message;
import app.swapr.chat.repository.ConversationRepository;
import app.swapr.chat.repository.MessageRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class ConversationServiceImpl implements ConversationService {

  static final int MAX_BODY_LENGTH = 2000;
  static final int DEFAULT_CONVERSATION_LIMIT = 20;
  static final int MAX_CONVERSATION_LIMIT = 50;
  static final int DEFAULT_MESSAGE_LIMIT = 50;
  static final int MAX_MESSAGE_LIMIT = 100;
  private static final String CURSOR_SEPARATOR = "|";

  private final ConversationRepository conversationRepository;
  private final MessageRepository messageRepository;
  private final ListingClient listingClient;
  private final Clock clock;
  private final Environment environment;

  ConversationServiceImpl(ConversationRepository conversationRepository, MessageRepository messageRepository,
      ListingClient listingClient, Clock clock, Environment environment) {
    this.conversationRepository = conversationRepository;
    this.messageRepository = messageRepository;
    this.listingClient = listingClient;
    this.clock = clock;
    this.environment = environment;
  }

  @Override
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  public StartedConversation start(UUID callerId, String bearerToken, StartConversationRequest request)
      throws ValidationException, ConflictException, ListingServiceUnavailableException,
      DataIntegrityViolationException {
    UUID listingId = request.listingId();
    if (listingId == null) {
      throw invalid("listingId", "is required");
    }
    Optional<Conversation> existing = conversationRepository.findByListingIdAndInterestedUserId(listingId, callerId);
    if (existing.isPresent()) {
      return new StartedConversation(withLatest(existing.get()), false);
    }
    UUID ownerId = switch (listingClient.lookup(bearerToken, listingId)) {
      case ListingLookup.OwnerView owned -> throw invalid("listingId", "must be another user's listing");
      case ListingLookup.NotAvailable gone -> throw new ConflictException("listing is not available");
      case ListingLookup.PublicView available -> available.ownerId();
    };
    Conversation conversation = new Conversation(UUID.randomUUID(), listingId, ownerId, callerId, now());
    try {
      conversationRepository.saveAndFlush(conversation);
    } catch (DataIntegrityViolationException e) {
      Conversation winner = conversationRepository.findByListingIdAndInterestedUserId(listingId, callerId)
          .orElseThrow(() -> e);
      return new StartedConversation(withLatest(winner), false);
    }
    return new StartedConversation(ConversationResponse.from(conversation, null), true);
  }

  @Override
  @Transactional(readOnly = true)
  public ConversationResponse get(UUID callerId, UUID id) throws NotFoundException {
    return withLatest(participantConversation(callerId, id));
  }

  @Override
  @Transactional(readOnly = true)
  public ConversationPage list(UUID callerId, String cursor, Integer limit) throws ValidationException {
    int size = limit == null ? DEFAULT_CONVERSATION_LIMIT : limit;
    List<FieldError> errors = new ArrayList<>();
    if (size < 1 || size > MAX_CONVERSATION_LIMIT) {
      errors.add(new FieldError("limit", "must be a whole number from 1 to " + MAX_CONVERSATION_LIMIT));
    }
    Optional<Position> after = cursor == null ? Optional.empty() : Position.decode(cursor);
    if (cursor != null && after.isEmpty()) {
      errors.add(new FieldError("cursor", "is not a valid cursor"));
    }
    if (!errors.isEmpty()) {
      throw new ValidationException(errors);
    }
    PageRequest window = PageRequest.ofSize(size + 1);
    List<Conversation> rows = after
        .map(p -> conversationRepository.pageAfter(callerId, p.lastActivityAt(), p.id(), window))
        .orElseGet(() -> conversationRepository.firstPage(callerId, window));
    List<Conversation> items = rows.size() > size ? rows.subList(0, size) : rows;
    String nextCursor = rows.size() > size ? Position.of(items.get(size - 1)).encode() : null;
    Map<UUID, Message> latest = latestByConversation(items);
    return new ConversationPage(
        items.stream().map(c -> ConversationResponse.from(c, latest.get(c.id()))).toList(), nextCursor);
  }

  @Override
  @Transactional(readOnly = true)
  public MessageList messages(UUID callerId, UUID id, UUID after, Integer limit)
      throws NotFoundException, ValidationException {
    participantConversation(callerId, id);
    int size = limit == null ? DEFAULT_MESSAGE_LIMIT : limit;
    List<FieldError> errors = new ArrayList<>();
    if (size < 1 || size > MAX_MESSAGE_LIMIT) {
      errors.add(new FieldError("limit", "must be a whole number from 1 to " + MAX_MESSAGE_LIMIT));
    }
    Optional<Message> anchor = Optional.empty();
    if (after != null) {
      anchor = messageRepository.findById(after).filter(m -> m.conversationId().equals(id));
      if (anchor.isEmpty()) {
        errors.add(new FieldError("after", "must be a message of this conversation"));
      }
    }
    if (!errors.isEmpty()) {
      throw new ValidationException(errors);
    }
    PageRequest window = PageRequest.ofSize(size);
    List<Message> rows = anchor
        .map(m -> messageRepository.pageAfter(id, m.createdAt(), m.id(), window))
        .orElseGet(() -> messageRepository.firstPage(id, window));
    return new MessageList(rows.stream().map(MessageResponse::from).toList());
  }

  @Override
  public MessageResponse send(UUID callerId, UUID id, SendMessageRequest request)
      throws NotFoundException, ValidationException {
    Conversation conversation = conversationRepository.findByIdForUpdate(id)
        .filter(c -> c.hasParticipant(callerId))
        .orElseThrow(() -> new NotFoundException("conversation not found"));
    bodyError(request.body()).ifPresent(error -> {
      throw new ValidationException(List.of(error));
    });
    return append(conversation, at -> new Message(UUID.randomUUID(), id, callerId, request.body(), at));
  }

  @Override
  public MessageResponse postSystemMessage(SystemMessageRequest request) throws ValidationException {
    validate(request);
    conversationRepository.insertIfAbsent(UUID.randomUUID(), request.listingId(), request.ownerId(),
        request.interestedUserId(), now());
    Conversation conversation = conversationRepository
        .findByListingAndInterestedUserForUpdate(request.listingId(), request.interestedUserId())
        .orElseThrow();
    return append(conversation,
        at -> Message.system(UUID.randomUUID(), conversation.id(), request.offerId(), request.body(), at));
  }

  @Override
  public void deleteAllForUser(UUID userId) throws NotFoundException {
    if (!environment.acceptsProfiles(Profiles.of("qa"))) {
      throw new NotFoundException("resource not found");
    }
    conversationRepository.deleteAllForUser(userId);
  }

  private static void validate(SystemMessageRequest request) throws ValidationException {
    List<FieldError> errors = new ArrayList<>();
    requireId(errors, "listingId", request.listingId());
    requireId(errors, "ownerId", request.ownerId());
    requireId(errors, "interestedUserId", request.interestedUserId());
    requireId(errors, "offerId", request.offerId());
    if (request.interestedUserId() != null && request.interestedUserId().equals(request.ownerId())) {
      errors.add(new FieldError("interestedUserId", "must not be the owner"));
    }
    bodyError(request.body()).ifPresent(errors::add);
    if (!errors.isEmpty()) {
      throw new ValidationException(errors);
    }
  }

  private static void requireId(List<FieldError> errors, String field, UUID id) {
    if (id == null) {
      errors.add(new FieldError(field, "is required"));
    }
  }

  private MessageResponse append(Conversation conversation, Function<Instant, Message> messageAt) {
    Instant earliest = conversation.lastActivityAt().plus(1, ChronoUnit.MICROS);
    Instant clockNow = now();
    Message message = messageAt.apply(clockNow.isBefore(earliest) ? earliest : clockNow);
    messageRepository.save(message);
    conversation.recordActivity(message.createdAt());
    conversationRepository.save(conversation);
    return MessageResponse.from(message);
  }

  private static Optional<FieldError> bodyError(String body) {
    if (body == null || body.isBlank()) {
      return Optional.of(new FieldError("body", "must not be blank"));
    }
    if (body.length() > MAX_BODY_LENGTH) {
      return Optional.of(new FieldError("body", "must be at most " + MAX_BODY_LENGTH + " characters"));
    }
    return Optional.empty();
  }

  private Conversation participantConversation(UUID callerId, UUID id) throws NotFoundException {
    return conversationRepository.findById(id)
        .filter(c -> c.hasParticipant(callerId))
        .orElseThrow(() -> new NotFoundException("conversation not found"));
  }

  private ConversationResponse withLatest(Conversation conversation) {
    return ConversationResponse.from(conversation, latestByConversation(List.of(conversation))
        .get(conversation.id()));
  }

  private Map<UUID, Message> latestByConversation(List<Conversation> conversations) {
    if (conversations.isEmpty()) {
      return Map.of();
    }
    List<UUID> ids = conversations.stream().map(Conversation::id).toList();
    return messageRepository.latestOfEach(ids).stream()
        .collect(Collectors.toMap(Message::conversationId, Function.identity()));
  }

  private Instant now() {
    return Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
  }

  private static ValidationException invalid(String field, String message) {
    return new ValidationException(List.of(new FieldError(field, message)));
  }

  private record Position(Instant lastActivityAt, UUID id) {

    static Position of(Conversation conversation) {
      return new Position(conversation.lastActivityAt(), conversation.id());
    }

    String encode() {
      return Base64.getUrlEncoder().withoutPadding()
          .encodeToString((lastActivityAt + CURSOR_SEPARATOR + id).getBytes(StandardCharsets.UTF_8));
    }

    static Optional<Position> decode(String cursor) {
      try {
        String text = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
        int split = text.indexOf(CURSOR_SEPARATOR);
        return Optional.of(new Position(Instant.parse(text.substring(0, split)),
            UUID.fromString(text.substring(split + 1))));
      } catch (RuntimeException e) {
        return Optional.empty();
      }
    }
  }
}
