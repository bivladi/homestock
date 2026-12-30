package dev.homestock.inventory.adapter.in.web;

import dev.homestock.inventory.domain.exception.AlreadyOnListException;
import dev.homestock.inventory.domain.exception.AlreadyUndoneException;
import dev.homestock.inventory.domain.exception.CannotUndoException;
import dev.homestock.inventory.domain.exception.ChangeNotFoundException;
import dev.homestock.inventory.domain.exception.EntryIsDoneException;
import dev.homestock.inventory.domain.exception.EntryIsLowException;
import dev.homestock.inventory.domain.exception.EntryIsOrderedException;
import dev.homestock.inventory.domain.exception.EntryNotFoundException;
import dev.homestock.inventory.domain.exception.InvalidChangeException;
import dev.homestock.inventory.domain.exception.InvalidEntryException;
import dev.homestock.inventory.domain.exception.InvalidItemException;
import dev.homestock.inventory.domain.exception.InvalidPlaceException;
import dev.homestock.inventory.domain.exception.ItemNotFoundException;
import dev.homestock.inventory.domain.exception.NameTakenException;
import dev.homestock.inventory.domain.exception.NoneLeftException;
import dev.homestock.inventory.domain.exception.NotCountedException;
import dev.homestock.inventory.domain.exception.PlaceNotFoundException;
import dev.homestock.inventory.domain.exception.TooManyEntriesException;
import dev.homestock.inventory.domain.exception.TooManyItemsException;
import dev.homestock.inventory.domain.exception.TooManyPlacesException;
import dev.homestock.inventory.domain.exception.VersionConflictException;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Answers of the items, places, changes and shopping list API that are not a success. The codes are
 * listed in contracts/openapi.yaml. Refused access is answered by CommonProblems in households.
 */
@RestControllerAdvice(basePackageClasses = InventoryProblems.class)
class InventoryProblems {
  @ExceptionHandler
  ProblemDetail placeNotFound(PlaceNotFoundException e) {
    return problem(HttpStatus.NOT_FOUND, "place-not-found", e.getMessage());
  }

  @ExceptionHandler
  ProblemDetail itemNotFound(ItemNotFoundException e) {
    return problem(HttpStatus.NOT_FOUND, "item-not-found", e.getMessage());
  }

  @ExceptionHandler
  ProblemDetail invalid(InvalidItemException e) {
    var answer = problem(HttpStatus.BAD_REQUEST, "invalid-item", e.getMessage());
    answer.setProperty("field", e.field());
    return answer;
  }

  @ExceptionHandler
  ProblemDetail tooMany(TooManyItemsException e) {
    return problem(HttpStatus.CONFLICT, "too-many-items", e.getMessage());
  }

  @ExceptionHandler
  ProblemDetail invalid(InvalidPlaceException e) {
    var answer = problem(HttpStatus.BAD_REQUEST, "invalid-place", e.getMessage());
    answer.setProperty("field", e.field());
    return answer;
  }

  @ExceptionHandler
  ProblemDetail nameTaken(NameTakenException e) {
    var answer = problem(HttpStatus.CONFLICT, "name-taken", e.getMessage());
    answer.setProperty("field", "name");
    return answer;
  }

  @ExceptionHandler
  ProblemDetail tooMany(TooManyPlacesException e) {
    return problem(HttpStatus.CONFLICT, "too-many-places", e.getMessage());
  }

  @ExceptionHandler
  ProblemDetail conflict(VersionConflictException e) {
    return problem(HttpStatus.CONFLICT, "version-conflict", e.getMessage());
  }

  @ExceptionHandler
  ProblemDetail changeNotFound(ChangeNotFoundException e) {
    return problem(HttpStatus.NOT_FOUND, "change-not-found", e.getMessage());
  }

  @ExceptionHandler
  ProblemDetail noneLeft(NoneLeftException e) {
    return problem(HttpStatus.CONFLICT, "none-left", e.getMessage());
  }

  @ExceptionHandler
  ProblemDetail notCounted(NotCountedException e) {
    return problem(HttpStatus.CONFLICT, "not-counted", e.getMessage());
  }

  @ExceptionHandler
  ProblemDetail alreadyUndone(AlreadyUndoneException e) {
    return problem(HttpStatus.CONFLICT, "already-undone", e.getMessage());
  }

  @ExceptionHandler
  ProblemDetail cannotUndo(CannotUndoException e) {
    return problem(HttpStatus.CONFLICT, "cannot-undo", e.getMessage());
  }

  @ExceptionHandler
  ProblemDetail invalid(InvalidChangeException e) {
    var answer = problem(HttpStatus.BAD_REQUEST, "invalid-change", e.getMessage());
    answer.setProperty("field", e.field());
    return answer;
  }

  @ExceptionHandler
  ProblemDetail entryNotFound(EntryNotFoundException e) {
    return problem(HttpStatus.NOT_FOUND, "entry-not-found", e.getMessage());
  }

  @ExceptionHandler
  ProblemDetail alreadyOnList(AlreadyOnListException e) {
    return problem(HttpStatus.CONFLICT, "already-on-list", e.getMessage());
  }

  @ExceptionHandler
  ProblemDetail tooMany(TooManyEntriesException e) {
    return problem(HttpStatus.CONFLICT, "too-many-entries", e.getMessage());
  }

  @ExceptionHandler
  ProblemDetail entryIsLow(EntryIsLowException e) {
    return problem(HttpStatus.CONFLICT, "entry-is-low", e.getMessage());
  }

  @ExceptionHandler
  ProblemDetail entryIsOrdered(EntryIsOrderedException e) {
    return problem(HttpStatus.CONFLICT, "entry-is-ordered", e.getMessage());
  }

  @ExceptionHandler
  ProblemDetail entryIsDone(EntryIsDoneException e) {
    return problem(HttpStatus.CONFLICT, "entry-is-done", e.getMessage());
  }

  @ExceptionHandler
  ProblemDetail invalid(InvalidEntryException e) {
    var answer = problem(HttpStatus.BAD_REQUEST, "invalid-entry", e.getMessage());
    answer.setProperty("field", e.field());
    return answer;
  }

  private static ProblemDetail problem(HttpStatus status, String code, @Nullable String detail) {
    var problem = ProblemDetail.forStatusAndDetail(status, detail);
    problem.setProperty("code", code);
    return problem;
  }
}
