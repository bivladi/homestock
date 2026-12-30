package dev.homestock.inventory.application.service;

import dev.homestock.households.application.port.in.HouseholdAccess;
import dev.homestock.inventory.application.port.in.ManageItems;
import dev.homestock.inventory.application.port.in.command.AddItem;
import dev.homestock.inventory.application.port.in.command.ChangeItem;
import dev.homestock.inventory.application.port.in.view.ItemView;
import dev.homestock.inventory.application.port.out.ItemChangeStore;
import dev.homestock.inventory.application.port.out.ItemStore;
import dev.homestock.inventory.application.port.out.PlaceStore;
import dev.homestock.inventory.domain.enums.ChangeKind;
import dev.homestock.inventory.domain.exception.InvalidItemException;
import dev.homestock.inventory.domain.exception.ItemNotFoundException;
import dev.homestock.inventory.domain.exception.NameTakenException;
import dev.homestock.inventory.domain.exception.TooManyItemsException;
import dev.homestock.inventory.domain.exception.VersionConflictException;
import dev.homestock.inventory.domain.model.Effect;
import dev.homestock.inventory.domain.model.Item;
import dev.homestock.inventory.domain.model.ItemChanges;
import dev.homestock.inventory.domain.model.ItemDetails;
import dev.homestock.inventory.domain.model.NewItem;
import dev.homestock.inventory.domain.policy.Effects;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The items of a household. Every change here holds the lock of the household, so names, the limit,
 * places and repeated requests are checked without another change in between. It then locks the
 * item, because people who use it lock only that.
 */
@Service
class ItemService implements ManageItems {
  private static final Logger log = LoggerFactory.getLogger(ItemService.class);
  private static final int MAX_ITEMS = 1000;

  private final HouseholdAccess access;
  private final ItemStore items;
  private final ItemChangeStore changes;
  private final PlaceStore places;
  private final LowItems lowItems;
  private final ItemViews views;

  ItemService(
      HouseholdAccess access,
      ItemStore items,
      ItemChangeStore changes,
      PlaceStore places,
      LowItems lowItems,
      ItemViews views) {
    this.access = access;
    this.items = items;
    this.changes = changes;
    this.places = places;
    this.lowItems = lowItems;
    this.views = views;
  }

  @Override
  @Transactional(readOnly = true)
  public List<ItemView> list(UUID userId, UUID householdId) {
    access.requireMember(userId, householdId);
    return views.views(items.listOf(householdId));
  }

  @Override
  @Transactional(readOnly = true)
  public ItemView get(UUID userId, UUID householdId, UUID itemId) {
    access.requireMember(userId, householdId);
    return views.view(find(householdId, itemId));
  }

  @Override
  @Transactional
  public ItemView add(UUID userId, UUID householdId, UUID key, AddItem added) {
    var newItem = newItem(added);
    access.requireMayChangeItems(userId, householdId);
    var earlier = changes.itemAddedWith(householdId, key);
    if (earlier.isPresent()) {
      return views.view(find(householdId, earlier.get()));
    }
    if (items.findByName(householdId, newItem.details().name()).isPresent()) {
      throw new NameTakenException();
    }
    requirePlaces(householdId, newItem.placeIds());
    if (items.count(householdId) >= MAX_ITEMS) {
      throw new TooManyItemsException();
    }
    var item = items.add(householdId, newItem);
    changes.added(householdId, item, userId, key);
    lowItems.check(householdId, item);
    log.info("Item {} added to household {} by user {}", item.id(), householdId, userId);
    return views.view(item);
  }

  @Override
  @Transactional
  public ItemView change(UUID userId, UUID householdId, UUID itemId, ChangeItem asked) {
    var change = itemChanges(asked);
    access.requireMayChangeItems(userId, householdId);
    var item = lock(householdId, itemId);
    if (item.version() != asked.version()) {
      throw new VersionConflictException();
    }
    var details = change.appliedTo(item.details());
    var placeIds = Objects.requireNonNullElse(change.placeIds(), item.placeIds());
    var corrected = amountEffect(item, change);
    var marked = change.runningLow() == null ? null : Effects.mark(item, change.runningLow());
    if (details.equals(item.details())
        && placeIds.equals(item.placeIds())
        && corrected == null
        && marked == null) {
      return views.view(item);
    }
    // The same item may get its own name in other case.
    if (items
        .findByName(householdId, details.name())
        .filter(id -> !id.equals(itemId))
        .isPresent()) {
      throw new NameTakenException();
    }
    requirePlaces(householdId, placeIds);
    var after =
        new Item(itemId, details, item.amount(), item.runningLow(), placeIds, item.version());
    if (corrected != null) {
      after = after.after(corrected);
      changes.record(householdId, after, ChangeKind.CORRECTED, corrected, userId);
    }
    if (marked != null) {
      after = after.after(marked);
      changes.record(householdId, after, ChangeKind.RUNNING_LOW, marked, userId);
    }
    var changed = items.save(after);
    lowItems.check(householdId, changed);
    log.info("Item {} of household {} changed by user {}", itemId, householdId, userId);
    return views.view(changed);
  }

  @Override
  @Transactional
  public void remove(UUID userId, UUID householdId, UUID itemId) {
    access.requireMayChangeItems(userId, householdId);
    var item = lock(householdId, itemId);
    items.remove(itemId);
    changes.removed(householdId, item, userId);
    lowItems.forget(householdId, itemId);
    log.info("Item {} removed from household {} by user {}", itemId, householdId, userId);
  }

  private static NewItem newItem(AddItem added) {
    var placeIds = placeIds(added.placeIds());
    var minimum = Objects.requireNonNullElse(added.minimum(), ItemDetails.PRESET_MINIMUM);
    return new NewItem(
        new ItemDetails(added.name(), added.unit(), minimum),
        added.amount(),
        placeIds == null ? Set.of() : placeIds);
  }

  private static ItemChanges itemChanges(ChangeItem asked) {
    return new ItemChanges(
        asked.name(),
        asked.unit(),
        asked.minimum(),
        placeIds(asked.placeIds()),
        asked.amount(),
        asked.counted(),
        asked.runningLow());
  }

  private static @Nullable Set<UUID> placeIds(@Nullable List<UUID> ids) {
    if (ids == null) {
      return null;
    }
    // JSON can hold a null inside a list, whatever the type says.
    if (ids.stream().anyMatch(Objects::isNull)) {
      throw new InvalidItemException("placeIds", "One of the places does not exist.");
    }
    return ids.stream().collect(Collectors.toUnmodifiableSet());
  }

  private static @Nullable Effect amountEffect(Item item, ItemChanges change) {
    if (change.amount() != null) {
      return Effects.correct(item, change.amount());
    }
    if (Boolean.FALSE.equals(change.counted())) {
      return Effects.stopCounting(item);
    }
    if (Boolean.TRUE.equals(change.counted()) && item.amount() == null) {
      throw new InvalidItemException("amount", "Say how many there are.");
    }
    return null;
  }

  private Item lock(UUID householdId, UUID itemId) {
    return items.lock(householdId, itemId).orElseThrow(ItemNotFoundException::new);
  }

  private Item find(UUID householdId, UUID itemId) {
    return items.find(householdId, itemId).orElseThrow(ItemNotFoundException::new);
  }

  private void requirePlaces(UUID householdId, Set<UUID> placeIds) {
    if (!places.allExist(householdId, placeIds)) {
      throw new InvalidItemException("placeIds", "One of the places does not exist.");
    }
  }
}
