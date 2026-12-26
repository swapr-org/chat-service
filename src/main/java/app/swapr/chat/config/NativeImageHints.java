package app.swapr.chat.config;

import app.swapr.chat.dto.ConversationPage;
import app.swapr.chat.dto.ConversationResponse;
import app.swapr.chat.dto.ListingSummary;
import app.swapr.chat.dto.MessageList;
import app.swapr.chat.dto.MessageResponse;
import app.swapr.chat.dto.SendMessageRequest;
import app.swapr.chat.dto.StartConversationRequest;
import app.swapr.chat.dto.SystemMessageRequest;
import app.swapr.chat.exception.FieldError;
import java.util.UUID;
import org.springframework.aot.hint.BindingReflectionHintsRegistrar;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.ImportRuntimeHints;

@Configuration(proxyBeanMethods = false)
@ImportRuntimeHints(NativeImageHints.class)
class NativeImageHints implements RuntimeHintsRegistrar {

  @Override
  public void registerHints(RuntimeHints hints, ClassLoader classLoader) {
    hints.reflection().registerType(UUID[].class);
    new BindingReflectionHintsRegistrar().registerReflectionHints(hints.reflection(),
        FieldError.class, StartConversationRequest.class, SendMessageRequest.class, MessageResponse.class,
        ConversationResponse.class, ConversationPage.class, MessageList.class, ListingSummary.class,
        SystemMessageRequest.class);
  }
}
