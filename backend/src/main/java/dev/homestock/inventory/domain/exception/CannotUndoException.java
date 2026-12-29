package dev.homestock.inventory.domain.exception;

/** The change is of a kind that stays, or the item has changed too much since (spec 2.3). */
public class CannotUndoException extends RuntimeException {
  public CannotUndoException() {
    super("This can no longer be undone.");
  }
}
