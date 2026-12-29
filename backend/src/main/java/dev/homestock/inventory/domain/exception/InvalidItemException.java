package dev.homestock.inventory.domain.exception;

/** A value of an item breaks a rule of spec 2.1. The message is for people. */
public class InvalidItemException extends RuntimeException {
  private final String field;

  public InvalidItemException(String field, String message) {
    super(message);
    this.field = field;
  }

  public String field() {
    return field;
  }
}
