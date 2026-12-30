package dev.homestock.inventory.domain.exception;

/** An order must be put back before it can be removed. */
public class EntryIsOrderedException extends RuntimeException {
  public EntryIsOrderedException() {
    super("This is on its way. Put it back first.");
  }
}
