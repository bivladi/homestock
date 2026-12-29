package dev.homestock.inventory.domain.exception;

/** A value of a change is missing or out of range. The message is for people. */
public class InvalidChangeException extends RuntimeException {
  private final String field;

  public InvalidChangeException(String field, String message) {
    super(message);
    this.field = field;
  }

  public String field() {
    return field;
  }
}
