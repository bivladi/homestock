package dev.homestock.inventory.application.service;

import dev.homestock.households.application.port.in.HouseholdAccess;
import dev.homestock.inventory.application.port.in.RecordChanges;
import dev.homestock.inventory.application.port.in.view.ChangePageView;
import dev.homestock.inventory.application.port.in.view.ChangeView;
import dev.homestock.inventory.application.port.out.EntryStore;
import dev.homestock.inventory.application.port.out.ItemChangeStore;
import dev.homestock.inventory.application.port.out.ItemStore;
import dev.homestock.inventory.domain.enums.ChangeKind;
import dev.homestock.inventory.domain.exception.AlreadyUndoneException;
import dev.homestock.inventory.domain.exception.ChangeNotFoundException;
import dev.homestock.inventory.domain.exception.ItemNotFoundException;
import dev.homestock.inventory.domain.model.Item;
import dev.homestock.inventory.domain.model.ItemChange;
import dev.homestock.inventory.domain.policy.Effects;
import dev.homestock.inventory.domain.policy.ShoppingRules;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Taps on the items of a household. Each locks only its item, so people wait for each other only
 * when they use the same thing.
 */
@Service
class ChangeService implements RecordChanges {
  private static final Logger log = LoggerFactory.getLogger(ChangeService.class);
  private static final int PAGE_SIZE = 50;

  private final HouseholdAccess access;
  private final ItemStore items;
  private final ItemChangeStore changes;
  private final EntryStore entries;
  private final LowItems lowItems;
  private final ChangeViews views;

  ChangeService(
      HouseholdAccess access,
      ItemStore items,
      ItemChangeStore changes,
      EntryStore entries,
      LowItems lowItems,
      ChangeViews views) {
    this.access = access;
    this.items = items;
    this.changes = changes;
    this.entries = entries;
    this.lowItems = lowItems;
    this.views = views;
  }

  @Override
  @Transactional
  public ChangeView use(UUID userId, UUID householdId, UUID key, UUID itemId, int quantity) {
    access.requireMayChangeAmounts(userId, householdId);
    // Before the item is looked for: a repeated tap has its answer even if the item is gone.
    var earlier = changes.findByKey(householdId, key);
    if (earlier.isPresent()) {
      return views.view(earlier.get());
    }
    var item = lock(householdId, itemId);
    // Again, because the first tap may have held the lock until now.
    earlier = changes.findByKey(householdId, key);
    if (earlier.isPresent()) {
      return views.view(earlier.get());
    }
    var effect = Effects.use(item, quantity);
    var after = items.save(item.after(effect));
    var id = changes.recordOnce(householdId, after, ChangeKind.USED, effect, userId, key, null);
    lowItems.check(householdId, after);
    log.info("Item {} of household {} used by user {}", itemId, householdId, userId);
    return views.view(find(householdId, id));
  }

  @Override
  @Transactional
  public ChangeView undo(UUID userId, UUID householdId, UUID key, UUID changeId) {
    access.requireMayChangeAmounts(userId, householdId);
    var earlier = changes.findByKey(householdId, key);
    if (earlier.isPresent()) {
      return views.view(earlier.get());
    }
    var itemId = changes.itemOf(householdId, changeId).orElseThrow(ChangeNotFoundException::new);
    var item = lock(householdId, itemId);
    earlier = changes.findByKey(householdId, key);
    if (earlier.isPresent()) {
      return views.view(earlier.get());
    }
    var change = find(householdId, changeId);
    if (change.undone()) {
      throw new AlreadyUndoneException();
    }
    var effect = Effects.undo(item, change.kind(), change.effect());
    var after = items.save(item.after(effect));
    var id = changes.recordOnce(householdId, after, ChangeKind.UNDO, effect, userId, key, changeId);
    reopen(householdId, change);
    lowItems.check(householdId, after);
    log.info("Change {} of household {} undone by user {}", changeId, householdId, userId);
    return views.view(find(householdId, id));
  }

  @Override
  @Transactional(readOnly = true)
  public ChangeView get(UUID userId, UUID householdId, UUID changeId) {
    access.requireMember(userId, householdId);
    return views.view(find(householdId, changeId));
  }

  @Override
  @Transactional(readOnly = true)
  public ChangePageView list(
      UUID userId, UUID householdId, @Nullable UUID itemId, @Nullable UUID before) {
    access.requireMember(userId, householdId);
    // One more than a page, to know whether there are older ones.
    var found = changes.list(householdId, itemId, before, PAGE_SIZE + 1);
    return new ChangePageView(
        views.views(found.subList(0, Math.min(found.size(), PAGE_SIZE))), found.size() > PAGE_SIZE);
  }

  /** Undoing "bought" or "arrived" brings the entry back, unless the item has a new one. */
  private void reopen(UUID householdId, ItemChange change) {
    if (change.entryId() == null) {
      return;
    }
    var done = entries.lock(householdId, change.entryId()).orElseThrow();
    var open = entries.open(householdId, change.itemId()).orElse(null);
    if (ShoppingRules.reopens(done, change.kind(), open)) {
      if (open != null) {
        entries.remove(open.id());
      }
      entries.save(done.reopened());
    }
  }

  private Item lock(UUID householdId, UUID itemId) {
    return items.lock(householdId, itemId).orElseThrow(ItemNotFoundException::new);
  }

  private ItemChange find(UUID householdId, UUID changeId) {
    return changes.find(householdId, changeId).orElseThrow(ChangeNotFoundException::new);
  }
}
