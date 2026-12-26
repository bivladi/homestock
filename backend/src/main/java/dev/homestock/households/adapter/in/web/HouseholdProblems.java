package dev.homestock.households.adapter.in.web;

import dev.homestock.households.domain.exception.AlreadyMemberException;
import dev.homestock.households.domain.exception.HouseholdNotFoundException;
import dev.homestock.households.domain.exception.InvalidHouseholdException;
import dev.homestock.households.domain.exception.InvalidInvitationException;
import dev.homestock.households.domain.exception.InvitationNotFoundException;
import dev.homestock.households.domain.exception.InvitationNotValidException;
import dev.homestock.households.domain.exception.LastOwnerException;
import dev.homestock.households.domain.exception.MemberNotFoundException;
import dev.homestock.households.domain.exception.NotAllowedException;
import dev.homestock.households.domain.exception.TooManyInvitationsException;
import dev.homestock.households.domain.exception.VersionConflictException;
import dev.homestock.households.domain.exception.WrongAccountException;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Answers of the households API that are not a success, as Problem Details (RFC 9457) with a stable
 * code. The codes are listed in contracts/openapi.yaml.
 */
@RestControllerAdvice(basePackageClasses = HouseholdProblems.class)
class HouseholdProblems {
  @ExceptionHandler
  ProblemDetail notFound(HouseholdNotFoundException e) {
    return problem(HttpStatus.NOT_FOUND, "household-not-found", e.getMessage());
  }

  /** An id that is not a UUID cannot name a household either. */
  @ExceptionHandler
  ProblemDetail notFound(MethodArgumentTypeMismatchException e) {
    return notFound(new HouseholdNotFoundException());
  }

  @ExceptionHandler
  ProblemDetail memberNotFound(MemberNotFoundException e) {
    return problem(HttpStatus.NOT_FOUND, "member-not-found", e.getMessage());
  }

  @ExceptionHandler
  ProblemDetail lastOwner(LastOwnerException e) {
    return problem(HttpStatus.CONFLICT, "last-owner", e.getMessage());
  }

  @ExceptionHandler
  ProblemDetail notAllowed(NotAllowedException e) {
    return problem(HttpStatus.FORBIDDEN, "not-allowed", e.getMessage());
  }

  @ExceptionHandler
  ProblemDetail conflict(VersionConflictException e) {
    return problem(HttpStatus.CONFLICT, "version-conflict", e.getMessage());
  }

  @ExceptionHandler
  ProblemDetail invalid(InvalidHouseholdException e) {
    var problem = problem(HttpStatus.BAD_REQUEST, "invalid-household", e.getMessage());
    problem.setProperty("field", e.field());
    return problem;
  }

  @ExceptionHandler
  ProblemDetail invalid(InvalidInvitationException e) {
    var problem = problem(HttpStatus.BAD_REQUEST, "invalid-invitation", e.getMessage());
    problem.setProperty("field", e.field());
    return problem;
  }

  @ExceptionHandler
  ProblemDetail alreadyMember(AlreadyMemberException e) {
    return problem(HttpStatus.CONFLICT, "already-member", e.getMessage());
  }

  @ExceptionHandler
  ProblemDetail tooManyInvitations(TooManyInvitationsException e) {
    return problem(HttpStatus.CONFLICT, "too-many-invitations", e.getMessage());
  }

  @ExceptionHandler
  ProblemDetail invitationNotFound(InvitationNotFoundException e) {
    return problem(HttpStatus.NOT_FOUND, "invitation-not-found", e.getMessage());
  }

  @ExceptionHandler
  ProblemDetail invitationNotValid(InvitationNotValidException e) {
    return problem(HttpStatus.NOT_FOUND, "invitation-not-valid", e.getMessage());
  }

  @ExceptionHandler
  ProblemDetail wrongAccount(WrongAccountException e) {
    return problem(HttpStatus.FORBIDDEN, "wrong-account", e.getMessage());
  }

  @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentNotValidException.class})
  ProblemDetail invalidRequest(Exception e) {
    return problem(
        HttpStatus.BAD_REQUEST, "invalid-request", "The request does not match the API.");
  }

  private static ProblemDetail problem(HttpStatus status, String code, @Nullable String detail) {
    var problem = ProblemDetail.forStatusAndDetail(status, detail);
    problem.setProperty("code", code);
    return problem;
  }
}
