package dev.homestock.inventory.domain.exception;

/** Only an item that is counted can be used. */
public class NotCountedException extends RuntimeException {
  public NotCountedException() {
    super("This item is not counted.");
  }
}
