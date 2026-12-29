package dev.homestock.households.adapter.in.web;

import static dev.homestock.households.adapter.in.web.CommonProblems.problem;

import dev.homestock.households.domain.exception.AlreadyMemberException;
import dev.homestock.households.domain.exception.InvalidHouseholdException;
import dev.homestock.households.domain.exception.InvalidInvitationException;
import dev.homestock.households.domain.exception.InvitationNotFoundException;
import dev.homestock.households.domain.exception.InvitationNotValidException;
import dev.homestock.households.domain.exception.LastOwnerException;
import dev.homestock.households.domain.exception.MemberNotFoundException;
import dev.homestock.households.domain.exception.TooManyInvitationsException;
import dev.homestock.households.domain.exception.VersionConflictException;
import dev.homestock.households.domain.exception.WrongAccountException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Answers of the households API that are not a success, as Problem Details (RFC 9457) with a stable
 * code. The codes are listed in contracts/openapi.yaml. See also CommonProblems.
 */
@RestControllerAdvice(basePackageClasses = HouseholdProblems.class)
class HouseholdProblems {
  @ExceptionHandler
  ProblemDetail memberNotFound(MemberNotFoundException e) {
    return problem(HttpStatus.NOT_FOUND, "member-not-found", e.getMessage());
  }

  @ExceptionHandler
  ProblemDetail lastOwner(LastOwnerException e) {
    return problem(HttpStatus.CONFLICT, "last-owner", e.getMessage());
  }

  @ExceptionHandler
  ProblemDetail conflict(VersionConflictException e) {
    return problem(HttpStatus.CONFLICT, "version-conflict", e.getMessage());
  }

  @ExceptionHandler
  ProblemDetail invalid(InvalidHouseholdException e) {
    var answer = problem(HttpStatus.BAD_REQUEST, "invalid-household", e.getMessage());
    answer.setProperty("field", e.field());
    return answer;
  }

  @ExceptionHandler
  ProblemDetail invalid(InvalidInvitationException e) {
    var answer = problem(HttpStatus.BAD_REQUEST, "invalid-invitation", e.getMessage());
    answer.setProperty("field", e.field());
    return answer;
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
}
