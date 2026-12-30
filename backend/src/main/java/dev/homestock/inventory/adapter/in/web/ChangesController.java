package dev.homestock.inventory.adapter.in.web;

import dev.homestock.contract.Change;
import dev.homestock.contract.ChangePage;
import dev.homestock.contract.ChangeType;
import dev.homestock.contract.ChangesApi;
import dev.homestock.contract.NewChange;
import dev.homestock.identity.application.port.in.CurrentUser;
import dev.homestock.inventory.application.port.in.RecordChanges;
import dev.homestock.inventory.domain.exception.InvalidChangeException;
import dev.homestock.inventory.domain.model.ItemChange;
import java.net.URI;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** Translates between the contract and the use cases for changes. No rules live here. */
@RestController
class ChangesController implements ChangesApi {
  private final RecordChanges changes;
  private final CurrentUser currentUser;

  ChangesController(RecordChanges changes, CurrentUser currentUser) {
    this.changes = changes;
    this.currentUser = currentUser;
  }

  @Override
  public ResponseEntity<ChangePage> listChanges(
      UUID householdId, @Nullable UUID itemId, @Nullable UUID before) {
    var page = changes.list(currentUser.id(), householdId, itemId, before);
    return ResponseEntity.ok(
        new ChangePage(
            page.changes().stream().map(ChangesController::change).toList(), page.more()));
  }

  @Override
  public ResponseEntity<Change> addChange(
      UUID idempotencyKey, UUID householdId, NewChange newChange) {
    var userId = currentUser.id();
    var change =
        switch (newChange.type()) {
          case USED ->
              changes.use(
                  userId,
                  householdId,
                  idempotencyKey,
                  required("itemId", newChange.itemId()),
                  Objects.requireNonNullElse(newChange.quantity(), 1));
          case UNDO ->
              changes.undo(
                  userId, householdId, idempotencyKey, required("changeId", newChange.changeId()));
        };
    return ResponseEntity.created(
            URI.create("/api/households/" + householdId + "/changes/" + change.id()))
        .body(change(change));
  }

  @Override
  public ResponseEntity<Change> getChange(UUID householdId, UUID changeId) {
    return ResponseEntity.ok(change(changes.get(currentUser.id(), householdId, changeId)));
  }

  private static UUID required(String field, @Nullable UUID id) {
    if (id == null) {
      throw new InvalidChangeException(field, "The " + field + " is missing.");
    }
    return id;
  }

  private static Change change(ItemChange change) {
    return new Change(
        change.id(),
        ChangeType.valueOf(change.kind().name()),
        change.itemId(),
        change.itemName(),
        change.itemRemoved(),
        change.userName(),
        change.at().atOffset(ZoneOffset.UTC),
        change.effect().difference(),
        change.amountAfter(),
        change.effect().counting(),
        change.effect().runningLow(),
        change.undoes(),
        change.undone(),
        change.undoable());
  }
}
