package dev.homestock.inventory.domain.exception;

/** A value of a place breaks a rule of spec 2.2. The message is for people. */
public class InvalidPlaceException extends RuntimeException {
  private final String field;

  public InvalidPlaceException(String field, String message) {
    super(message);
    this.field = field;
  }

  public String field() {
    return field;
  }
}
