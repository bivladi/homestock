package dev.homestock.households.domain.exception;

/** The change is based on an older version: someone else changed the household first. */
public final class VersionConflictException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public VersionConflictException() {
    super("Someone else changed this household. Reload to see the latest version.");
  }
}
