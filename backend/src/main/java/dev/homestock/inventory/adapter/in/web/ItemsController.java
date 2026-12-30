package dev.homestock.inventory.adapter.in.web;

import dev.homestock.contract.Item;
import dev.homestock.contract.ItemChanges;
import dev.homestock.contract.ItemsApi;
import dev.homestock.contract.NewItem;
import dev.homestock.identity.application.port.in.CurrentUser;
import dev.homestock.inventory.application.port.in.ManageItems;
import dev.homestock.inventory.domain.exception.InvalidItemException;
import dev.homestock.inventory.domain.model.ItemDetails;
import java.net.URI;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** Translates between the contract and the use cases for items. No rules live here. */
@RestController
class ItemsController implements ItemsApi {
  private final ManageItems items;
  private final CurrentUser currentUser;

  ItemsController(ManageItems items, CurrentUser currentUser) {
    this.items = items;
    this.currentUser = currentUser;
  }

  @Override
  public ResponseEntity<List<Item>> listItems(UUID householdId) {
    return ResponseEntity.ok(
        items.list(currentUser.id(), householdId).stream().map(ItemsController::item).toList());
  }

  @Override
  public ResponseEntity<Item> addItem(UUID idempotencyKey, UUID householdId, NewItem newItem) {
    var minimum = Objects.requireNonNullElse(newItem.minimum(), ItemDetails.PRESET_MINIMUM);
    var placeIds = placeIds(newItem.placeIds());
    var item =
        items.add(
            currentUser.id(),
            householdId,
            idempotencyKey,
            new dev.homestock.inventory.domain.model.NewItem(
                new ItemDetails(newItem.name(), newItem.unit(), minimum),
                newItem.amount(),
                placeIds == null ? Set.of() : placeIds));
    return ResponseEntity.created(
            URI.create("/api/households/" + householdId + "/items/" + item.id()))
        .body(item(item));
  }

  @Override
  public ResponseEntity<Item> getItem(UUID householdId, UUID itemId) {
    return ResponseEntity.ok(item(items.get(currentUser.id(), householdId, itemId)));
  }

  @Override
  public ResponseEntity<Item> changeItem(UUID householdId, UUID itemId, ItemChanges changes) {
    var item =
        items.change(
            currentUser.id(),
            householdId,
            itemId,
            changes.version(),
            new dev.homestock.inventory.domain.model.ItemChanges(
                changes.name(),
                changes.unit(),
                changes.minimum(),
                placeIds(changes.placeIds()),
                changes.amount(),
                changes.counted(),
                changes.runningLow()));
    return ResponseEntity.ok(item(item));
  }

  @Override
  public ResponseEntity<Void> removeItem(UUID householdId, UUID itemId) {
    items.remove(currentUser.id(), householdId, itemId);
    return ResponseEntity.noContent().build();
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

  private static Item item(dev.homestock.inventory.domain.model.Item item) {
    return new Item(
        item.id(),
        item.details().name(),
        item.details().unit(),
        item.amount(),
        item.details().minimum(),
        item.low(),
        item.runningLow(),
        item.placeIds().stream().sorted().toList(),
        item.version());
  }
}
