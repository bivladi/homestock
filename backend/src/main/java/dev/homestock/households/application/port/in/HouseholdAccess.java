package dev.homestock.households.application.port.in;

import dev.homestock.households.domain.exception.HouseholdNotFoundException;
import java.util.UUID;
import org.springframework.modulith.NamedInterface;

/**
 * What a person may do in a household, for modules that keep data of households. The only input
 * port of this module that others may use. Every call needs a running transaction.
 */
@NamedInterface("access")
public interface HouseholdAccess {
  /**
   * For showing something of the household.
   *
   * @throws HouseholdNotFoundException when the user is not a member, or there is no such household
   */
  void requireMember(UUID userId, UUID householdId);

  /**
   * For changing items and places. Locks the household until the transaction ends and checks the
   * role after that, so two such changes to one household never overlap.
   *
   * @throws HouseholdNotFoundException as for {@link #requireMember}
   */
  void requireMayChangeItems(UUID userId, UUID householdId);

  /**
   * For changing how much there is of one item. Locks nothing, so that people who tap never wait
   * for each other: the caller locks the item. A caller who needs both locks takes this module's
   * first.
   *
   * @throws HouseholdNotFoundException as for {@link #requireMember}
   */
  void requireMayChangeAmounts(UUID userId, UUID householdId);
}
