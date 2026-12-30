package dev.homestock.inventory.application.service;

import dev.homestock.inventory.application.port.out.EntryStore;
import dev.homestock.inventory.domain.model.Entry;
import dev.homestock.inventory.domain.model.Item;
import dev.homestock.inventory.domain.policy.ShoppingRules;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Keeps the "to buy" list in step with the items. Every service that changes an item calls this in
 * the same transaction, while it holds the lock of the item.
 */
@Service
class LowItems {
  private static final Logger log = LoggerFactory.getLogger(LowItems.class);

  private final EntryStore entries;

  LowItems(EntryStore entries) {
    this.entries = entries;
  }

  /** Puts a low item on the list, and takes one off that is not low any more. */
  void check(UUID householdId, Item after) {
    var open = entries.open(householdId, after.id()).orElse(null);
    switch (ShoppingRules.upkeep(after, open)) {
      case ADD -> {
        entries.addForLowItem(householdId, after.id());
        log.info("Item {} of household {} is low and to buy", after.id(), householdId);
      }
      case REMOVE -> {
        if (open != null) {
          entries.remove(open.id());
          log.info("Item {} of household {} is no longer to buy", after.id(), householdId);
        }
      }
      case KEEP -> {}
    }
  }

  /** For an item that is gone: nobody buys it any more, even if it is on its way. */
  void forget(UUID householdId, UUID itemId) {
    entries.open(householdId, itemId).map(Entry::id).ifPresent(entries::remove);
  }
}
