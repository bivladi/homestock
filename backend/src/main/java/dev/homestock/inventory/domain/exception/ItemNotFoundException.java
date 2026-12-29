package dev.homestock.inventory.domain.exception;

/** There is no such item in this household, or it was removed. */
public class ItemNotFoundException extends RuntimeException {
  public ItemNotFoundException() {
    super("This item does not exist.");
  }
}
