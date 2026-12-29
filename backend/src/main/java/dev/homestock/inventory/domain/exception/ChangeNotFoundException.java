package dev.homestock.inventory.domain.exception;

/** There is no such change in this household. */
public class ChangeNotFoundException extends RuntimeException {
  public ChangeNotFoundException() {
    super("This change does not exist.");
  }
}
