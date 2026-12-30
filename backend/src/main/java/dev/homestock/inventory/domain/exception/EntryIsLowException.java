package dev.homestock.inventory.domain.exception;

/** An entry stays while its item is low. */
public class EntryIsLowException extends RuntimeException {
  public EntryIsLowException() {
    super("This item is low, so it stays on the list.");
  }
}
