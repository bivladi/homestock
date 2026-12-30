package dev.homestock.households.application.port.out;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.modulith.NamedInterface;

/**
 * How much there is to buy, for the list of households. This module does not know the "to buy"
 * list: the module that keeps it implements this. Every call needs a running transaction.
 */
@NamedInterface("counts")
public interface ToBuyCounts {
  /** Households without anything to buy may be missing. */
  Map<UUID, Integer> toBuy(Set<UUID> householdIds);
}
