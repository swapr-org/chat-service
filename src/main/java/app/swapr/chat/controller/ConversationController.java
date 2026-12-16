package app.swapr.chat.controller;

import app.swapr.chat.dto.ConversationPage;
import app.swapr.chat.dto.ConversationResponse;
import app.swapr.chat.dto.MessageList;
import app.swapr.chat.dto.MessageResponse;
import app.swapr.chat.dto.SendMessageRequest;
import app.swapr.chat.dto.StartConversationRequest;
import app.swapr.chat.dto.StartedConversation;
import app.swapr.chat.exception.ConflictException;
import app.swapr.chat.exception.ListingServiceUnavailableException;
import app.swapr.chat.exception.NotFoundException;
import app.swapr.chat.exception.ValidationException;
import app.swapr.chat.service.ConversationService;
import java.net.URI;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/conversations")
class ConversationController {

  private final ConversationService conversationService;

  ConversationController(ConversationService conversationService) {
    this.conversationService = conversationService;
  }

  @PostMapping
  ResponseEntity<ConversationResponse> start(@AuthenticationPrincipal Jwt jwt,
      @RequestBody StartConversationRequest request)
      throws ValidationException, ConflictException, ListingServiceUnavailableException,
      DataIntegrityViolationException {
    StartedConversation started = conversationService.start(userId(jwt), jwt.getTokenValue(), request);
    ConversationResponse conversation = started.conversation();
    if (started.created()) {
      return ResponseEntity.created(URI.create("/v1/conversations/" + conversation.id())).body(conversation);
    }
    return ResponseEntity.ok(conversation);
  }

  @GetMapping
  ConversationPage list(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String cursor,
      @RequestParam(required = false) Integer limit) throws ValidationException {
    return conversationService.list(userId(jwt), cursor, limit);
  }

  @GetMapping("/{id}")
  ConversationResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) throws NotFoundException {
    return conversationService.get(userId(jwt), id);
  }

  @GetMapping("/{id}/messages")
  MessageList messages(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
      @RequestParam(required = false) UUID after, @RequestParam(required = false) Integer limit)
      throws NotFoundException, ValidationException {
    return conversationService.messages(userId(jwt), id, after, limit);
  }

  @PostMapping("/{id}/messages")
  @ResponseStatus(HttpStatus.CREATED)
  MessageResponse send(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
      @RequestBody SendMessageRequest request) throws NotFoundException, ValidationException {
    return conversationService.send(userId(jwt), id, request);
  }

  private static UUID userId(Jwt jwt) {
    return UUID.fromString(jwt.getSubject());
  }
}
