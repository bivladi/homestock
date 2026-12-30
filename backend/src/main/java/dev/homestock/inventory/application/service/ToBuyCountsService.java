package dev.homestock.inventory.application.service;

import dev.homestock.households.application.port.out.ToBuyCounts;
import dev.homestock.inventory.application.port.out.EntryStore;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Tells the list of households how much there is to buy. The caller has checked the access. */
@Service
class ToBuyCountsService implements ToBuyCounts {
  private final EntryStore entries;

  ToBuyCountsService(EntryStore entries) {
    this.entries = entries;
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY, readOnly = true)
  public Map<UUID, Integer> toBuy(Set<UUID> householdIds) {
    return entries.countToBuy(householdIds);
  }
}
