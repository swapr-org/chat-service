package app.swapr.chat.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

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
import app.swapr.chat.model.MessageType;
import app.swapr.chat.repository.ConversationRepository;
import app.swapr.chat.repository.MessageRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.mock.env.MockEnvironment;

@ExtendWith(MockitoExtension.class)
class ConversationServiceImplTest {

  private static final Instant NOW = Instant.parse("2026-06-01T10:00:00Z");
  private static final String TOKEN = "caller-token";

  @Mock
  private ConversationRepository conversationRepository;
  @Mock
  private MessageRepository messageRepository;
  @Mock
  private ListingClient listingClient;

  private final MockEnvironment environment = new MockEnvironment();

  private ConversationService conversationService;

  private final UUID caller = UUID.randomUUID();
  private final UUID owner = UUID.randomUUID();
  private final UUID listingId = UUID.randomUUID();

  @BeforeEach
  void setUp() {
    Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    conversationService = new ConversationServiceImpl(conversationRepository, messageRepository, listingClient, clock,
        environment);
  }

  private Conversation conversation() {
    return new Conversation(UUID.randomUUID(), listingId, owner, caller, NOW.minusSeconds(60));
  }

  private static Message message(Conversation conversation, UUID sender, String body, Instant at) {
    return new Message(UUID.randomUUID(), conversation.id(), sender, body, at);
  }

  private static FieldError onlyError(ValidationException e) {
    assertThat(e.errors()).hasSize(1);
    return e.errors().get(0);
  }

  private static String cursor(Instant at, UUID id) {
    return Base64.getUrlEncoder().withoutPadding().encodeToString((at + "|" + id).getBytes(StandardCharsets.UTF_8));
  }

  @Test
  void startWithoutListingIdIsInvalidAndTouchesNothing() {
    assertThatThrownBy(() -> conversationService.start(caller, TOKEN, new StartConversationRequest(null)))
        .isInstanceOfSatisfying(ValidationException.class,
            e -> assertThat(onlyError(e).field()).isEqualTo("listingId"));

    verifyNoInteractions(conversationRepository, listingClient);
  }

  @Test
  void startReturnsExistingConversationWithoutAskingListingService() {
    Conversation existing = conversation();
    Message latest = message(existing, owner, "hi", NOW);
    when(conversationRepository.findByListingIdAndInterestedUserId(listingId, caller))
        .thenReturn(Optional.of(existing));
    when(messageRepository.latestOfEach(List.of(existing.id()))).thenReturn(List.of(latest));

    StartedConversation started = conversationService.start(caller, TOKEN, new StartConversationRequest(listingId));

    assertThat(started.created()).isFalse();
    assertThat(started.conversation().id()).isEqualTo(existing.id());
    assertThat(started.conversation().latestMessage().body()).isEqualTo("hi");
    verifyNoInteractions(listingClient);
  }

  @Test
  void startOnOwnListingIsInvalid() {
    when(conversationRepository.findByListingIdAndInterestedUserId(listingId, caller)).thenReturn(Optional.empty());
    when(listingClient.lookup(TOKEN, listingId)).thenReturn(new ListingLookup.OwnerView(caller, "AVAILABLE"));

    assertThatThrownBy(() -> conversationService.start(caller, TOKEN, new StartConversationRequest(listingId)))
        .isInstanceOfSatisfying(ValidationException.class, e -> {
          assertThat(onlyError(e).field()).isEqualTo("listingId");
          assertThat(onlyError(e).message()).isEqualTo("must be another user's listing");
        });
    verify(conversationRepository, never()).saveAndFlush(any());
  }

  @Test
  void startOnUnavailableListingConflicts() {
    when(conversationRepository.findByListingIdAndInterestedUserId(listingId, caller)).thenReturn(Optional.empty());
    when(listingClient.lookup(TOKEN, listingId)).thenReturn(new ListingLookup.NotAvailable());

    assertThatThrownBy(() -> conversationService.start(caller, TOKEN, new StartConversationRequest(listingId)))
        .isInstanceOf(ConflictException.class)
        .hasMessage("listing is not available");
    verify(conversationRepository, never()).saveAndFlush(any());
  }

  @Test
  void startStoresNothingWhenListingServiceFails() {
    when(conversationRepository.findByListingIdAndInterestedUserId(listingId, caller)).thenReturn(Optional.empty());
    when(listingClient.lookup(TOKEN, listingId)).thenThrow(new ListingServiceUnavailableException("down"));

    assertThatThrownBy(() -> conversationService.start(caller, TOKEN, new StartConversationRequest(listingId)))
        .isInstanceOf(ListingServiceUnavailableException.class);
    verify(conversationRepository, never()).saveAndFlush(any());
  }

  @Test
  void startCreatesConversationWithOwnerFromPublicView() {
    when(conversationRepository.findByListingIdAndInterestedUserId(listingId, caller)).thenReturn(Optional.empty());
    when(listingClient.lookup(TOKEN, listingId)).thenReturn(new ListingLookup.PublicView(owner));
    when(conversationRepository.saveAndFlush(any(Conversation.class))).thenAnswer(call -> call.getArgument(0));

    StartedConversation started = conversationService.start(caller, TOKEN, new StartConversationRequest(listingId));

    assertThat(started.created()).isTrue();
    ConversationResponse response = started.conversation();
    assertThat(response.listingId()).isEqualTo(listingId);
    assertThat(response.ownerId()).isEqualTo(owner);
    assertThat(response.interestedUserId()).isEqualTo(caller);
    assertThat(response.createdAt()).isEqualTo(NOW);
    assertThat(response.lastActivityAt()).isEqualTo(NOW);
    assertThat(response.latestMessage()).isNull();
    ArgumentCaptor<Conversation> saved = ArgumentCaptor.forClass(Conversation.class);
    verify(conversationRepository).saveAndFlush(saved.capture());
    assertThat(saved.getValue().id()).isEqualTo(response.id());
  }

  @Test
  void startLosingConcurrentRaceReturnsTheWinner() {
    Conversation winner = conversation();
    when(conversationRepository.findByListingIdAndInterestedUserId(listingId, caller))
        .thenReturn(Optional.empty(), Optional.of(winner));
    when(listingClient.lookup(TOKEN, listingId)).thenReturn(new ListingLookup.PublicView(owner));
    when(conversationRepository.saveAndFlush(any(Conversation.class)))
        .thenThrow(new DataIntegrityViolationException("duplicate"));
    when(messageRepository.latestOfEach(List.of(winner.id()))).thenReturn(List.of());

    StartedConversation started = conversationService.start(caller, TOKEN, new StartConversationRequest(listingId));

    assertThat(started.created()).isFalse();
    assertThat(started.conversation().id()).isEqualTo(winner.id());
  }

  @Test
  void getShowsConversationWithLatestMessageToBothParticipants() {
    Conversation conversation = conversation();
    Message latest = message(conversation, caller, "latest", NOW);
    when(conversationRepository.findById(conversation.id())).thenReturn(Optional.of(conversation));
    when(messageRepository.latestOfEach(List.of(conversation.id()))).thenReturn(List.of(latest));

    assertThat(conversationService.get(owner, conversation.id()).latestMessage().id()).isEqualTo(latest.id());
    assertThat(conversationService.get(caller, conversation.id()).id()).isEqualTo(conversation.id());
  }

  @Test
  void getHidesConversationFromOutsidersAndUnknownIds() {
    Conversation conversation = conversation();
    when(conversationRepository.findById(conversation.id())).thenReturn(Optional.of(conversation));
    UUID unknown = UUID.randomUUID();
    when(conversationRepository.findById(unknown)).thenReturn(Optional.empty());
    UUID outsider = UUID.randomUUID();

    assertThatThrownBy(() -> conversationService.get(outsider, conversation.id()))
        .isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> conversationService.get(outsider, unknown)).isInstanceOf(NotFoundException.class);
  }

  @Test
  void listAttachesLatestMessagesAndLeavesQuietConversationsNull() {
    Conversation busy = conversation();
    Conversation quiet = conversation();
    Message latest = message(busy, owner, "busy latest", NOW);
    when(conversationRepository.firstPage(eq(caller), any(Pageable.class))).thenReturn(List.of(busy, quiet));
    when(messageRepository.latestOfEach(List.of(busy.id(), quiet.id()))).thenReturn(List.of(latest));

    ConversationPage page = conversationService.list(caller, null, null);

    assertThat(page.nextCursor()).isNull();
    assertThat(page.items()).extracting(ConversationResponse::id).containsExactly(busy.id(), quiet.id());
    assertThat(page.items().get(0).latestMessage().body()).isEqualTo("busy latest");
    assertThat(page.items().get(1).latestMessage()).isNull();
  }

  @Test
  void listDefaultsToTwentyAndPagesThroughCursor() {
    Conversation first = conversation();
    Conversation second = conversation();
    when(conversationRepository.firstPage(eq(caller), any(Pageable.class))).thenReturn(List.of(first, second));
    when(messageRepository.latestOfEach(List.of(first.id()))).thenReturn(List.of());

    ConversationPage page = conversationService.list(caller, null, 1);

    assertThat(page.items()).extracting(ConversationResponse::id).containsExactly(first.id());
    assertThat(page.nextCursor()).isEqualTo(cursor(first.lastActivityAt(), first.id()));
    ArgumentCaptor<Pageable> window = ArgumentCaptor.forClass(Pageable.class);
    verify(conversationRepository).firstPage(eq(caller), window.capture());
    assertThat(window.getValue().getPageSize()).isEqualTo(2);
  }

  @Test
  void listResumesAfterCursorPosition() {
    Conversation after = conversation();
    Conversation next = conversation();
    when(conversationRepository.pageAfter(eq(caller), eq(after.lastActivityAt()), eq(after.id()),
        any(Pageable.class))).thenReturn(List.of(next));
    when(messageRepository.latestOfEach(List.of(next.id()))).thenReturn(List.of());

    ConversationPage page = conversationService.list(caller, cursor(after.lastActivityAt(), after.id()), null);

    assertThat(page.items()).extracting(ConversationResponse::id).containsExactly(next.id());
    assertThat(page.nextCursor()).isNull();
    ArgumentCaptor<Pageable> window = ArgumentCaptor.forClass(Pageable.class);
    verify(conversationRepository).pageAfter(eq(caller), any(), any(), window.capture());
    assertThat(window.getValue().getPageSize()).isEqualTo(21);
  }

  @Test
  void listRejectsBadLimitsAndCursor() {
    for (Integer limit : new Integer[] {0, 51}) {
      assertThatThrownBy(() -> conversationService.list(caller, null, limit))
          .isInstanceOfSatisfying(ValidationException.class,
              e -> assertThat(onlyError(e).field()).isEqualTo("limit"));
    }
    assertThatThrownBy(() -> conversationService.list(caller, "not-a-cursor", null))
        .isInstanceOfSatisfying(ValidationException.class,
            e -> assertThat(onlyError(e).field()).isEqualTo("cursor"));
    verifyNoInteractions(conversationRepository);
  }

  @Test
  void messagesWithoutAfterStartAtBeginningWithDefaultLimit() {
    Conversation conversation = conversation();
    Message first = message(conversation, owner, "one", NOW);
    when(conversationRepository.findById(conversation.id())).thenReturn(Optional.of(conversation));
    when(messageRepository.firstPage(eq(conversation.id()), any(Pageable.class))).thenReturn(List.of(first));

    MessageList list = conversationService.messages(caller, conversation.id(), null, null);

    assertThat(list.items()).extracting(MessageResponse::body).containsExactly("one");
    ArgumentCaptor<Pageable> window = ArgumentCaptor.forClass(Pageable.class);
    verify(messageRepository).firstPage(eq(conversation.id()), window.capture());
    assertThat(window.getValue().getPageSize()).isEqualTo(50);
  }

  @Test
  void messagesWithAfterContinueStrictlyAfterThatMessage() {
    Conversation conversation = conversation();
    Message seen = message(conversation, owner, "seen", NOW);
    Message newer = message(conversation, caller, "newer", NOW.plusSeconds(1));
    when(conversationRepository.findById(conversation.id())).thenReturn(Optional.of(conversation));
    when(messageRepository.findById(seen.id())).thenReturn(Optional.of(seen));
    when(messageRepository.pageAfter(eq(conversation.id()), eq(NOW), eq(seen.id()), any(Pageable.class)))
        .thenReturn(List.of(newer));

    MessageList list = conversationService.messages(caller, conversation.id(), seen.id(), 100);

    assertThat(list.items()).extracting(MessageResponse::body).containsExactly("newer");
  }

  @Test
  void messagesRejectsAfterFromAnotherConversationOrUnknown() {
    Conversation conversation = conversation();
    Conversation other = conversation();
    Message foreign = message(other, owner, "foreign", NOW);
    UUID unknown = UUID.randomUUID();
    when(conversationRepository.findById(conversation.id())).thenReturn(Optional.of(conversation));
    when(messageRepository.findById(foreign.id())).thenReturn(Optional.of(foreign));
    when(messageRepository.findById(unknown)).thenReturn(Optional.empty());

    for (UUID after : List.of(foreign.id(), unknown)) {
      assertThatThrownBy(() -> conversationService.messages(caller, conversation.id(), after, null))
          .isInstanceOfSatisfying(ValidationException.class,
              e -> assertThat(onlyError(e).field()).isEqualTo("after"));
    }
  }

  @Test
  void messagesRejectsBadLimit() {
    Conversation conversation = conversation();
    when(conversationRepository.findById(conversation.id())).thenReturn(Optional.of(conversation));

    for (Integer limit : new Integer[] {0, 101}) {
      assertThatThrownBy(() -> conversationService.messages(caller, conversation.id(), null, limit))
          .isInstanceOfSatisfying(ValidationException.class,
              e -> assertThat(onlyError(e).field()).isEqualTo("limit"));
    }
    verifyNoInteractions(messageRepository);
  }

  @Test
  void messagesAreHiddenFromOutsiders() {
    Conversation conversation = conversation();
    when(conversationRepository.findById(conversation.id())).thenReturn(Optional.of(conversation));

    assertThatThrownBy(() -> conversationService.messages(UUID.randomUUID(), conversation.id(), null, null))
        .isInstanceOf(NotFoundException.class);
    verifyNoInteractions(messageRepository);
  }

  @Test
  void sendStoresMessageAsIsAndMovesConversationActivity() {
    Conversation conversation = conversation();
    when(conversationRepository.findByIdForUpdate(conversation.id())).thenReturn(Optional.of(conversation));
    when(messageRepository.save(any(Message.class))).thenAnswer(call -> call.getArgument(0));
    String body = "  hello  ";

    MessageResponse sent = conversationService.send(owner, conversation.id(), new SendMessageRequest(body));

    assertThat(sent.senderId()).isEqualTo(owner);
    assertThat(sent.type()).isEqualTo(MessageType.USER);
    assertThat(sent.offerId()).isNull();
    assertThat(sent.conversationId()).isEqualTo(conversation.id());
    assertThat(sent.body()).isEqualTo(body);
    assertThat(sent.createdAt()).isEqualTo(NOW);
    assertThat(conversation.lastActivityAt()).isEqualTo(NOW);
    verify(conversationRepository).save(conversation);
  }

  @Test
  void sendTimesMessageAfterTheLatestActivityWhenTheClockIsNotLater() {
    Conversation conversation = new Conversation(UUID.randomUUID(), listingId, owner, caller, NOW.minusSeconds(60));
    conversation.recordActivity(NOW);
    when(conversationRepository.findByIdForUpdate(conversation.id())).thenReturn(Optional.of(conversation));
    when(messageRepository.save(any(Message.class))).thenAnswer(call -> call.getArgument(0));

    MessageResponse sent = conversationService.send(caller, conversation.id(), new SendMessageRequest("hi"));

    assertThat(sent.createdAt()).isEqualTo(Instant.parse("2026-06-01T10:00:00.000001Z"));
    assertThat(conversation.lastActivityAt()).isEqualTo(sent.createdAt());
  }

  @Test
  void sendRejectsBlankAndTooLongBodies() {
    Conversation conversation = conversation();
    when(conversationRepository.findByIdForUpdate(conversation.id())).thenReturn(Optional.of(conversation));
    String longest = "x".repeat(ConversationServiceImpl.MAX_BODY_LENGTH);

    for (String bad : new String[] {null, "", "   ", longest + "x"}) {
      assertThatThrownBy(() -> conversationService.send(caller, conversation.id(), new SendMessageRequest(bad)))
          .isInstanceOfSatisfying(ValidationException.class,
              e -> assertThat(onlyError(e).field()).isEqualTo("body"));
    }
    verifyNoInteractions(messageRepository);
    verify(conversationRepository, never()).save(any());
  }

  @Test
  void sendAcceptsBodyAtTheLimit() {
    Conversation conversation = conversation();
    when(conversationRepository.findByIdForUpdate(conversation.id())).thenReturn(Optional.of(conversation));
    when(messageRepository.save(any(Message.class))).thenAnswer(call -> call.getArgument(0));
    String longest = "x".repeat(ConversationServiceImpl.MAX_BODY_LENGTH);

    assertThat(conversationService.send(caller, conversation.id(), new SendMessageRequest(longest)).body())
        .isEqualTo(longest);
  }

  @Test
  void sendIsHiddenFromOutsiders() {
    Conversation conversation = conversation();
    when(conversationRepository.findByIdForUpdate(conversation.id())).thenReturn(Optional.of(conversation));

    assertThatThrownBy(() -> conversationService.send(UUID.randomUUID(), conversation.id(),
        new SendMessageRequest("hi"))).isInstanceOf(NotFoundException.class);
    verifyNoInteractions(messageRepository);
  }

  @Test
  void postSystemMessageCreatesTheConversationIfAbsentAndStoresSystemMessage() {
    UUID offerId = UUID.randomUUID();
    Conversation conversation = conversation();
    when(conversationRepository.findByListingAndInterestedUserForUpdate(listingId, caller))
        .thenReturn(Optional.of(conversation));

    MessageResponse posted = conversationService.postSystemMessage(
        new SystemMessageRequest(listingId, owner, caller, offerId, "Offer made"));

    verify(conversationRepository).insertIfAbsent(any(UUID.class), eq(listingId), eq(owner), eq(caller), eq(NOW));
    ArgumentCaptor<Message> saved = ArgumentCaptor.forClass(Message.class);
    verify(messageRepository).save(saved.capture());
    assertThat(saved.getValue().type()).isEqualTo(MessageType.SYSTEM);
    assertThat(saved.getValue().senderId()).isNull();
    assertThat(saved.getValue().offerId()).isEqualTo(offerId);
    assertThat(saved.getValue().body()).isEqualTo("Offer made");
    assertThat(posted).isEqualTo(MessageResponse.from(saved.getValue()));
    assertThat(posted.conversationId()).isEqualTo(conversation.id());
    assertThat(posted.createdAt()).isEqualTo(NOW);
    assertThat(conversation.lastActivityAt()).isEqualTo(NOW);
    verify(conversationRepository).save(conversation);
    verifyNoInteractions(listingClient);
  }

  @Test
  void postSystemMessageReportsEveryInvalidFieldAndStoresNothing() {
    assertThatThrownBy(() -> conversationService.postSystemMessage(
        new SystemMessageRequest(null, null, null, null, " ")))
        .isInstanceOfSatisfying(ValidationException.class, e -> assertThat(e.errors()).containsExactlyInAnyOrder(
            new FieldError("listingId", "is required"),
            new FieldError("ownerId", "is required"),
            new FieldError("interestedUserId", "is required"),
            new FieldError("offerId", "is required"),
            new FieldError("body", "must not be blank")));

    verifyNoInteractions(conversationRepository, messageRepository);
  }

  @Test
  void postSystemMessageRejectsTheOwnerAsInterestedUserAndTooLongBody() {
    String tooLong = "x".repeat(ConversationServiceImpl.MAX_BODY_LENGTH + 1);

    assertThatThrownBy(() -> conversationService.postSystemMessage(
        new SystemMessageRequest(listingId, owner, owner, UUID.randomUUID(), tooLong)))
        .isInstanceOfSatisfying(ValidationException.class, e -> assertThat(e.errors()).containsExactlyInAnyOrder(
            new FieldError("interestedUserId", "must not be the owner"),
            new FieldError("body", "must be at most 2000 characters")));

    verifyNoInteractions(conversationRepository, messageRepository);
  }

  @Test
  void postSystemMessageTimesMessageAfterTheLatestActivityWhenTheClockIsNotLater() {
    Conversation conversation = conversation();
    conversation.recordActivity(NOW.plusSeconds(5));
    when(conversationRepository.findByListingAndInterestedUserForUpdate(listingId, caller))
        .thenReturn(Optional.of(conversation));

    MessageResponse posted = conversationService.postSystemMessage(
        new SystemMessageRequest(listingId, owner, caller, UUID.randomUUID(), "Offer accepted"));

    assertThat(posted.createdAt()).isEqualTo(Instant.parse("2026-06-01T10:00:05.000001Z"));
    assertThat(conversation.lastActivityAt()).isEqualTo(posted.createdAt());
  }

  @Test
  void deleteAllForUserDeletesTheirConversationsUnderQa() {
    environment.setActiveProfiles("qa");

    conversationService.deleteAllForUser(caller);

    verify(conversationRepository).deleteAllForUser(caller);
  }

  @ParameterizedTest
  @ValueSource(strings = {"local", "prod"})
  void deleteAllForUserIsNotFoundAndDeletesNothingOutsideQa(String profile) {
    environment.setActiveProfiles(profile);

    assertThatThrownBy(() -> conversationService.deleteAllForUser(caller)).isInstanceOf(NotFoundException.class);
    verifyNoInteractions(conversationRepository, messageRepository);
  }
}
