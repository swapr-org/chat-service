package app.swapr.chat.controller;

import app.swapr.chat.dto.MessageResponse;
import app.swapr.chat.dto.SystemMessageRequest;
import app.swapr.chat.exception.ValidationException;
import app.swapr.chat.service.ConversationService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/v1/system-messages")
class InternalSystemMessageController {

  private final ConversationService conversationService;

  InternalSystemMessageController(ConversationService conversationService) {
    this.conversationService = conversationService;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  MessageResponse post(@RequestBody SystemMessageRequest request) throws ValidationException {
    return conversationService.postSystemMessage(request);
  }
}
