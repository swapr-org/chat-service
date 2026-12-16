package app.swapr.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import app.swapr.chat.repository.ConversationRepository;
import app.swapr.chat.repository.MessageRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.health.actuate.endpoint.CompositeHealthDescriptor;
import org.springframework.boot.health.actuate.endpoint.HealthDescriptor;
import org.springframework.boot.health.actuate.endpoint.HealthEndpoint;
import org.springframework.boot.health.contributor.Status;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(properties = {
    ChatServiceApplicationTest.NO_DATABASE,
    "INTERNAL_TOKEN=test-internal-token",
    "SUPABASE_URL=https://test-project.supabase.co",
    "CORS_ALLOWED_ORIGINS=https://qa.swapr.test"
})
@ActiveProfiles("qa")
@TestConstructor(autowireMode = AutowireMode.ALL)
class ChatServiceApplicationTest {

  static final String NO_DATABASE =
      "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration";

  @MockitoBean
  private ConversationRepository conversationRepository;

  @MockitoBean
  private MessageRepository messageRepository;

  private final HealthEndpoint health;

  ChatServiceApplicationTest(HealthEndpoint health) {
    this.health = health;
  }

  @Test
  void reportsHealthyWithoutDatabaseIndicator() {
    HealthDescriptor result = health.health();

    assertThat(result.getStatus()).isEqualTo(Status.UP);
    assertThat(((CompositeHealthDescriptor) result).getComponents()).doesNotContainKey("db");
  }

  @Test
  void livenessHoldsOnlyLivenessState() {
    HealthDescriptor liveness = health.healthForPath("liveness");

    assertThat(liveness.getStatus()).isEqualTo(Status.UP);
    assertThat(((CompositeHealthDescriptor) liveness).getComponents()).containsOnlyKeys("livenessState");
  }

  @Test
  void failsToStartWhenInternalTokenIsEmpty() {
    SpringApplicationBuilder app = new SpringApplicationBuilder(ChatServiceApplication.class)
        .profiles("qa")
        .initializers(context -> {
          GenericApplicationContext generic = (GenericApplicationContext) context;
          generic.registerBean(ConversationRepository.class, () -> mock(ConversationRepository.class));
          generic.registerBean(MessageRepository.class, () -> mock(MessageRepository.class));
        })
        .properties(
            NO_DATABASE,
            "server.port=0",
            "INTERNAL_TOKEN=",
            "SUPABASE_URL=https://test-project.supabase.co");

    assertThatThrownBy(app::run).rootCause().hasMessageContaining("INTERNAL_TOKEN");
  }
}
