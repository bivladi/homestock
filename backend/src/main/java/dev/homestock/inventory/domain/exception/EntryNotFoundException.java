package dev.homestock.inventory.domain.exception;

/** The list of this household has no such entry, or its item was removed. */
public class EntryNotFoundException extends RuntimeException {
  public EntryNotFoundException() {
    super("This is no longer on the list.");
  }
}
