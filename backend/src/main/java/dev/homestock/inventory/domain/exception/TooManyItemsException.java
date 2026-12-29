package dev.homestock.inventory.domain.exception;

/** The household has as many items as it may have: spec 2.1. */
public class TooManyItemsException extends RuntimeException {
  public TooManyItemsException() {
    super("A household can have 1000 items.");
  }
}
