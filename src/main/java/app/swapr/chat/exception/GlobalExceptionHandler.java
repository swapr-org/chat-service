package app.swapr.chat.exception;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
class GlobalExceptionHandler {

  @ExceptionHandler(ValidationException.class)
  ProblemDetail invalid(ValidationException exception, HttpServletRequest request) {
    return badRequest(exception.getMessage(), exception.errors(), request);
  }

  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  ProblemDetail badParameter(MethodArgumentTypeMismatchException exception, HttpServletRequest request) {
    ValidationException invalid =
        new ValidationException(List.of(new FieldError(exception.getName(), "is not valid")));
    return badRequest(invalid.getMessage(), invalid.errors(), request);
  }

  @ExceptionHandler(NotFoundException.class)
  ProblemDetail notFound(NotFoundException exception, HttpServletRequest request) {
    return problem(HttpStatus.NOT_FOUND, exception.getMessage(), request);
  }

  @ExceptionHandler(ConflictException.class)
  ProblemDetail conflict(ConflictException exception, HttpServletRequest request) {
    return problem(HttpStatus.CONFLICT, exception.getMessage(), request);
  }

  @ExceptionHandler(ListingServiceUnavailableException.class)
  ProblemDetail unavailable(ListingServiceUnavailableException exception, HttpServletRequest request) {
    return problem(HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage(), request);
  }

  private static ProblemDetail badRequest(String detail, List<FieldError> errors, HttpServletRequest request) {
    ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, detail, request);
    problem.setProperty("errors", errors);
    return problem;
  }

  private static ProblemDetail problem(HttpStatus status, String detail, HttpServletRequest request) {
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
    problem.setInstance(URI.create(request.getRequestURI()));
    return problem;
  }
}
