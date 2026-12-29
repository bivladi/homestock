package dev.homestock.inventory.domain.exception;

/** Another item or place of the household has this name, in upper or lower case. */
public class NameTakenException extends RuntimeException {
  public NameTakenException() {
    super("This name is already in use.");
  }
}
