package dev.homestock.inventory.domain.exception;

/** The household has as many places as it may have: spec 2.2. */
public class TooManyPlacesException extends RuntimeException {
  public TooManyPlacesException() {
    super("A household can have 50 places.");
  }
}
