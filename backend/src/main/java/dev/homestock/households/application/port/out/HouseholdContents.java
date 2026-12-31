package dev.homestock.households.application.port.out;

import java.util.UUID;
import org.springframework.modulith.NamedInterface;

/**
 * What another module keeps of a household, for deleting it. This module does not know what that
 * is: every module with data of a household implements this. Every call needs a running
 * transaction.
 */
@NamedInterface("contents")
public interface HouseholdContents {
  /**
   * Deletes everything of the household and leaves nothing behind. The household is locked. Changes
   * that run without that lock are waited for.
   */
  void deleteAll(UUID householdId);
}
