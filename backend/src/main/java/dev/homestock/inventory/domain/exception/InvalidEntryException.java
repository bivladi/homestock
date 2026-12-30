package dev.homestock.inventory.domain.exception;

/** A value of an entry of the list is missing or out of range. The message is for people. */
public class InvalidEntryException extends RuntimeException {
  private final String field;

  public InvalidEntryException(String field, String message) {
    super(message);
    this.field = field;
  }

  public String field() {
    return field;
  }
}
