package dev.homestock.inventory.domain.exception;

/** A change can be undone once. */
public class AlreadyUndoneException extends RuntimeException {
  public AlreadyUndoneException() {
    super("This was already undone.");
  }
}
