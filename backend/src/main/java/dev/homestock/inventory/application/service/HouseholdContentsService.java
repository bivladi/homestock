package dev.homestock.inventory.application.service;

import dev.homestock.households.application.port.out.HouseholdContents;
import dev.homestock.inventory.application.port.out.EntryStore;
import dev.homestock.inventory.application.port.out.ItemChangeStore;
import dev.homestock.inventory.application.port.out.ItemStore;
import dev.homestock.inventory.application.port.out.PlaceStore;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Deletes what this module keeps of a household. The caller has checked the role. */
@Service
class HouseholdContentsService implements HouseholdContents {
  private final ItemStore items;
  private final ItemChangeStore changes;
  private final EntryStore entries;
  private final PlaceStore places;

  HouseholdContentsService(
      ItemStore items, ItemChangeStore changes, EntryStore entries, PlaceStore places) {
    this.items = items;
    this.changes = changes;
    this.entries = entries;
    this.places = places;
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void deleteAll(UUID householdId) {
    // Whoever taps holds the item and not the household. Without this, a tap that is running could
    // add a change after they were deleted, or wait for this while this waits for it.
    items.lockAll(householdId);
    changes.removeAll(householdId);
    entries.removeAll(householdId);
    items.removeAll(householdId);
    places.removeAll(householdId);
  }
}
