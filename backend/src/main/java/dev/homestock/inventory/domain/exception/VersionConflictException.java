package dev.homestock.inventory.domain.exception;

/** Someone else changed it since the caller read it. */
public class VersionConflictException extends RuntimeException {
  public VersionConflictException() {
    super("Someone else changed this first.");
  }
}
