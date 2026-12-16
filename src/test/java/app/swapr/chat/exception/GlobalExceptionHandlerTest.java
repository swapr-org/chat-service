package app.swapr.chat.exception;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

class GlobalExceptionHandlerTest {

  private final GlobalExceptionHandler handler = new GlobalExceptionHandler();
  private final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/v1/conversations/42");

  private void assertProblem(ProblemDetail problem, HttpStatus status) {
    assertThat(problem.getStatus()).isEqualTo(status.value());
    assertThat(problem.getInstance()).isEqualTo(URI.create("/v1/conversations/42"));
  }

  @Test
  void validationBecomesBadRequestWithFieldErrors() {
    List<FieldError> errors = List.of(new FieldError("body", "must not be blank"));

    ProblemDetail problem = handler.invalid(new ValidationException(errors), request);

    assertProblem(problem, HttpStatus.BAD_REQUEST);
    assertThat(problem.getProperties()).containsEntry("errors", errors);
  }

  @Test
  void unparsableParameterBecomesBadRequestNamingIt() {
    MethodArgumentTypeMismatchException mismatch =
        new MethodArgumentTypeMismatchException("abc", Integer.class, "limit", null, null);

    ProblemDetail problem = handler.badParameter(mismatch, request);

    assertProblem(problem, HttpStatus.BAD_REQUEST);
    assertThat(problem.getProperties()).containsEntry("errors", List.of(new FieldError("limit", "is not valid")));
  }

  @Test
  void notFoundConflictAndUnavailableMapToTheirStatuses() {
    ProblemDetail notFound = handler.notFound(new NotFoundException("conversation not found"), request);
    ProblemDetail conflict = handler.conflict(new ConflictException("listing is not available"), request);

    assertProblem(notFound, HttpStatus.NOT_FOUND);
    assertProblem(conflict, HttpStatus.CONFLICT);
    assertThat(conflict.getDetail()).isEqualTo("listing is not available");
    assertProblem(handler.unavailable(new ListingServiceUnavailableException("down"), request),
        HttpStatus.SERVICE_UNAVAILABLE);
  }
}
