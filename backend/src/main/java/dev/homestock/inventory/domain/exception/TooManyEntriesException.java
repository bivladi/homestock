package dev.homestock.inventory.domain.exception;

/** People have added as many entries as they may: spec 2.4. */
public class TooManyEntriesException extends RuntimeException {
  public TooManyEntriesException() {
    super("A list can have 200 entries added by people.");
  }
}
