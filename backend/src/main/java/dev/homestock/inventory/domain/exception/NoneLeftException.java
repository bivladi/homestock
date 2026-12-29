package dev.homestock.inventory.domain.exception;

/** Somebody wants to use more of an item than there is. */
public class NoneLeftException extends RuntimeException {
  public NoneLeftException() {
    super("Nothing is left to use.");
  }
}
