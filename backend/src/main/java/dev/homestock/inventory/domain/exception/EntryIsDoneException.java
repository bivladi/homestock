package dev.homestock.inventory.domain.exception;

/** The entry was bought or has arrived. Only undoing that brings it back. */
public class EntryIsDoneException extends RuntimeException {
  public EntryIsDoneException() {
    super("This was already bought or has arrived.");
  }
}
