package dev.homestock.inventory.domain.exception;

/** The item has an open entry: to buy, or on its way. */
public class AlreadyOnListException extends RuntimeException {
  public AlreadyOnListException() {
    super("This item is already on the list.");
  }
}
