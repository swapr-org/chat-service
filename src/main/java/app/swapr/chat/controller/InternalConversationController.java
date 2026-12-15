package app.swapr.chat.controller;

import app.swapr.chat.service.ConversationService;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("qa")
@RequestMapping("/internal/v1/users")
class InternalConversationController {

  private final ConversationService conversationService;

  InternalConversationController(ConversationService conversationService) {
    this.conversationService = conversationService;
  }

  @DeleteMapping("/{userId}/conversations")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void deleteConversations(@PathVariable UUID userId) {
    conversationService.deleteAllForUser(userId);
  }
}
