package dev.homestock.households.adapter.in.web;

import dev.homestock.households.domain.exception.HouseholdNotFoundException;
import dev.homestock.households.domain.exception.NotAllowedException;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Problems that every controller can answer, also those of other modules: they check access with
 * HouseholdAccess, and its exceptions stay inside this module.
 */
@RestControllerAdvice
class CommonProblems {
  @ExceptionHandler
  ProblemDetail notFound(HouseholdNotFoundException e) {
    return problem(HttpStatus.NOT_FOUND, "household-not-found", e.getMessage());
  }

  /** An id in the path that is not a UUID cannot name a household either. A header is no name. */
  @ExceptionHandler
  ProblemDetail notAnId(MethodArgumentTypeMismatchException e) {
    return e.getParameter().hasParameterAnnotation(PathVariable.class)
        ? notFound(new HouseholdNotFoundException())
        : invalidRequest(e);
  }

  @ExceptionHandler
  ProblemDetail notAllowed(NotAllowedException e) {
    return problem(HttpStatus.FORBIDDEN, "not-allowed", e.getMessage());
  }

  @ExceptionHandler({
    HttpMessageNotReadableException.class,
    MethodArgumentNotValidException.class,
    MissingRequestHeaderException.class
  })
  ProblemDetail invalidRequest(Exception e) {
    return problem(
        HttpStatus.BAD_REQUEST, "invalid-request", "The request does not match the API.");
  }

  static ProblemDetail problem(HttpStatus status, String code, @Nullable String detail) {
    var problem = ProblemDetail.forStatusAndDetail(status, detail);
    problem.setProperty("code", code);
    return problem;
  }
}
