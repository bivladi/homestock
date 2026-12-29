package dev.homestock.inventory.domain.exception;

/** There is no such place in this household. */
public class PlaceNotFoundException extends RuntimeException {
  public PlaceNotFoundException() {
    super("This place does not exist.");
  }
}
