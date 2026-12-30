# Phase 1, Step 3: To Buy Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** What is low appears on one shared list by itself. Members order it, everyone sees that it is on its way, and when it arrives the amount goes up.

**Architecture:** A list entry is a row that the app or a person adds. Whenever an item changes, the same transaction, which already holds the item's lock, also corrects its entry. A third feature in the module `inventory`, `ManageShoppingList`, holds adding, ordering, buying and arriving. Bought and arrived are two more kinds of change, so the activity and undo work as for the others.

**Tech Stack:** as today, nothing new.

**Spec:** [docs/specs/002-core-domain.md](../specs/002-core-domain.md), sections 2.1, 2.3 to 2.6, 2.9 and 3.2 to 3.4.

## Decisions for approval

1. **Undoing "Arrived" puts the order back even if the item is on the list again.** An item that arrives and is still low gets a new entry at once. By spec 2.4 the order would then be lost, because "the item has a new entry". So an entry that the app added gives way to the order. An entry that a person added, or one that is ordered, stays, and only the amount changes.
2. **"Put back" for an item that is no longer low makes the entry a person's**, "added by Anna". Otherwise the app would remove it at the next tap, although spec 2.4 says that a person removes it.
3. **Ordering and arriving take two taps for counted items**: "Ordered" opens a field with the suggested number, and a second tap confirms. Items that are not counted and free text take one. "Everything arrived" asks nothing.
4. **Typing the name of an item adds the item, not a text.** While someone types, matching items are offered below the field.
5. **"Bought" cannot be undone for free text**, because it does not appear in the activity. It can be typed again.
6. **`households` asks for the number on the home page through a port that `inventory` implements.** `households` must not depend on `inventory` (spec 3.3). Deleting a household (step 5) can work the same way.

Decisions 1 and 2 correct the spec in Task 1. The high-level design does not change.

## Global Constraints

- Branch `phase-1/step-3-to-buy`. Commits follow Conventional Commits and have no `Co-Authored-By` line for an AI tool.
- An item has at most one open entry (`TO_BUY` or `ORDERED`). A low item always has one. An entry that the app added, that nobody ordered and whose item is not low does not exist.
- A quantity is a whole number from 1 to 9999. It is required for a counted item when it is ordered, bought or arrives, and ignored for anything else.
- Free text has 1 to 80 characters, by the same rules as names. A household has at most 200 open entries added by people.
- Every change of an entry carries its version. `POST` needs an `Idempotency-Key`.
- Everyone sees the list. Everyone except a VIEWER uses it. A non-member gets 404 `household-not-found`.
- **Locks:** household, then item, then entry, never the other way round. Ordering, buying, arriving and putting back lock the item and the entry. Adding locks the household first, for the limit. An entry's item id is read alone, before the locks.
- The amount always equals the sum of `amount_difference` of its changes.
- JPQL or method names only, never SQL. Logs carry ids, never names or texts.
- Everything works from 360 px wide.

## Review Focus

1. **An entry disappears or is ordered while somebody is about to tap it:** they read what happened ("Anna has already ordered this", "This is no longer on the list"), and the list is new. → Task 7
2. **"Everything arrived" on a bad connection, or tapped twice:** each order counts once, what failed stays on its way, and the person reads which ones. → Task 7
3. **The item changed between ordering and arriving:** counting stopped or started, it was renamed or removed. → Task 4
4. **Undo after the item was ordered again, used, or marked again:** nothing appears twice, and no order is lost. → Tasks 1 and 4
5. **Items that were low before this step:** they are on the list right after the update. → Task 2

## File Structure

```text
backend/src/main/java/dev/homestock
├── households
│   ├── application/port/out   ToBuyCounts                   published; implemented by inventory
│   └── domain/model           HouseholdSummary: + toBuy
└── inventory
    ├── domain/model           Entry, ListEntry, NewEntry
    ├── domain/enums           EntryStatus, Upkeep; ChangeKind: + BOUGHT, ARRIVED
    ├── domain/policy          ShoppingRules; changed: Effects
    ├── domain/exception       EntryNotFound, AlreadyOnList, EntryIsLow, EntryIsOrdered, EntryIsDone,
    │                          TooManyEntries, InvalidEntry (…Exception)
    ├── application            ManageShoppingList, ShoppingListService, EntryStore,
    │                          LowItems (service: keeps entries in step with items)
    └── adapter                in.web: ShoppingListController; out.persistence: EntryPersistenceAdapter
backend/src/main/resources/db/migration/V8__shopping_list_entry.sql
web/src/features/inventory
├── ToBuy.tsx, AddEntry.tsx, EntryRow.tsx       the tab, the field, one entry
├── entryText.ts                                "1 left, minimum 2", "ordered by Anna, yesterday"
├── useEntryPatch.ts                            sends a change and says what happened
└── changed: ItemPage.tsx, useTap.ts, inventoryCalls.ts, changeText.ts
web/src/features/households                     changed: HouseholdPage.tsx, Home.tsx
```

---

### Task 1: The rules of the list

**Files:** create `Entry.java`, `EntryStatus.java`, `Upkeep.java`, `ShoppingRules.java`, the exceptions, `ShoppingRulesTest.java`; modify `ChangeKind.java`, `Effects.java`, `ItemChange.java`, `EffectsTest.java`, spec 2.3 and 2.4.

**Produces:**

```java
/** @param addedBy null when the app added it because the item is low */
public record Entry(UUID id, @Nullable UUID itemId, @Nullable String text, EntryStatus status,
    @Nullable Integer quantity, @Nullable UUID addedBy, @Nullable UUID orderedBy, long version) {}

public enum Upkeep { ADD, REMOVE, KEEP }

public final class ShoppingRules {
  static Upkeep upkeep(Item item, @Nullable Entry open);
  static @Nullable Integer suggestion(Item item, Entry entry);  // null: not counted
  static boolean removable(@Nullable Item item, Entry entry);
  static boolean reopens(Entry done, ChangeKind kind, @Nullable Entry open);
}

// Effects
static Effect receive(Item item, @Nullable Integer quantity);   // InvalidEntryException, field "quantity"
```

- [ ] **Step 1: Write the failing tests.** `ShoppingRulesTest`:

| Case | Expected |
|---|---|
| low, no open entry | ADD |
| low, any open entry; not low, none | KEEP |
| not low, TO_BUY added by the app | REMOVE |
| not low, TO_BUY added by a person; not low, ORDERED | KEEP |
| suggestion: 1 of minimum 4; 5 of 4; 0 of 0 | 3; 1; 1 |
| suggestion for an order of 8; for one without a number, 1 of 4 | 8; 3 |
| suggestion, not counted | null |
| removable: TO_BUY not low; TO_BUY text | true |
| removable: TO_BUY low; ORDERED | false |
| undo ARRIVED: no open entry; one from the app | reopens |
| undo ARRIVED: open entry from a person; an ORDERED one | does not |
| undo BOUGHT: entry from a person, none open or one from the app | reopens |
| undo BOUGHT: entry from the app | does not |

  `EffectsTest`:

| Item | Change | Expected |
|---|---|---|
| 1 | receive 8 | +8, then 9 |
| 1, marked | receive 8 | +8 and `runningLow` false |
| not counted, marked | receive, with or without a number | only `runningLow` false |
| not counted, not marked | receive | nothing: all three null |
| 1 | receive null, 0, 10000; 9999 receives 1 | `InvalidEntryException`, `quantity` |
| 9, received 8 | undo | −8, then 1 |
| 9, received 8 and lost the mark | undo | −8 and `runningLow` true |
| the same, but marked again since | undo | −8, the mark stays |
| 5, received 8 | undo | `CannotUndoException` |
| received 8, not counted any more | undo | `CannotUndoException` |
| not counted, received | undo | the mark comes back if it was lost and is not there |

  `ItemChange`: BOUGHT and ARRIVED are `undoable`.
- [ ] **Step 2:** `./gradlew :backend:test` → FAIL: the names do not exist.
- [ ] **Step 3: Implement.** Pure functions. Spec 2.4 gets decisions 1 and 2. Spec 2.3 says that undoing "Arrived" or "Bought" is not refused because of the mark.
- [ ] **Step 4:** `just lint-java test-java` → PASS. **Commit** `feat(backend): rules for the to buy list`

### Task 2: The list fills itself

**Files:** create `V8__shopping_list_entry.sql`, `EntryStore.java`, `EntryPersistenceAdapter.java`, its entity and repository, `LowItems.java`, `ShoppingListIntegrationTest.java`; modify `ItemService`, `ChangeService`.

**Produces:**

```java
public interface EntryStore {
  Optional<Entry> open(UUID householdId, UUID itemId);
  Entry addForLowItem(UUID householdId, UUID itemId);
  void remove(UUID entryId);
  // Tasks 3 and 4 add to it
}

/** Called after every change of an item, with the item locked. */
class LowItems { void check(UUID householdId, Item after); }
```

- [ ] **Step 1: Write the failing tests.** Each reads the table after a call through the API:
  - An item added with 1 of minimum 2 has one entry, TO_BUY, without a person. One with 2 has none.
  - Using it from 2 to 1 adds the entry, using it again adds no second one, and undoing until 2 removes it.
  - Marking adds it, and taking the mark away removes it. So do correcting, stopping to count, and a new minimum, in both directions.
  - Removing the item removes its open entry, also an ordered one.
  - **At the same moment:** two people use the item from 3 to 1: one entry.
  - The table refuses a second open entry for an item, an entry with both an item and a text or with neither, an unknown status, and an ORDERED entry without a person.
  - **Migration:** a database at V7 with a low, a marked, a fine, a removed low and an uncounted item has two entries after V8. The test uses its own schema and Flyway's `target`.
- [ ] **Step 2:** `just test-java` → FAIL.
- [ ] **Step 3: Implement.** Columns as in spec 3.2, plus `idempotency_key` with `unique (household_id, idempotency_key)`, and `ordered_at`. A unique index on `item_id` where the status is TO_BUY or ORDERED. `item_change` gets the kinds BOUGHT and ARRIVED, and `entry_id … on delete set null`, because an entry that came back can be removed.
- [ ] **Step 4:** `just lint-java test-java` → PASS. **Commit** `feat(backend): put low items on the to buy list`

### Task 3: See, add and remove entries

**Files:** create `ManageShoppingList.java`, `ShoppingListService.java`, `ShoppingListController.java`, `ListEntry.java`, `NewEntry.java`, `ShoppingListApiIntegrationTest.java`; modify the contract, `EntryStore`, `InventoryProblems`, `Action.CHANGE_AMOUNTS` ("changing amounts and the shopping list"), spec 3.4.

**Produces:**

```java
public interface ManageShoppingList {
  List<ListEntry> list(UUID userId, UUID householdId, @Nullable EntryStatus status);
  ListEntry get(UUID userId, UUID householdId, UUID entryId);
  ListEntry add(UUID userId, UUID householdId, UUID key, NewEntry entry);
  void remove(UUID userId, UUID householdId, UUID entryId);
  // Task 4: ListEntry change(UUID userId, UUID householdId, UUID entryId, long version,
  //             EntryStatus status, @Nullable Integer quantity);
}
```

**Contract** (tag `shopping-list`): `listEntries` (`?status=TO_BUY` or `ORDERED`), `addEntry`, `getEntry`, `changeEntry`, `removeEntry`.

| Schema | Fields |
|---|---|
| `Entry` | id, status, version, name (of the item, or the text), itemId?, unit?, amount?, minimum?, low, quantity?, suggestedQuantity?, addedBy?, orderedBy?, orderedAt?, removable, changeId? |
| `NewEntry` | itemId? or text? |
| `EntryChanges` | version, status, quantity? |

`addedBy` and `orderedBy` are names, also of people who left. `changeId` is there once an item was bought or arrived, for undoing it. New codes: 404 `entry-not-found`; 409 `already-on-list`, `entry-is-low`, `entry-is-ordered`, `entry-is-done`, `too-many-entries`; 400 `invalid-entry` with `field`.

- [ ] **Step 1: Contract**, with a `changeEntry` that throws until Task 4. `just test-fast-tooling` → PASS.
- [ ] **Step 2: Write the failing tests.**
  - Access: viewer 403 for adding, changing and removing, 200 for reading; stranger 404; no token 401; no key 400.
  - An item that is not low, and a text, are added with 201 and `Location`, and name who added them. The same key twice adds one. After the entry was removed, the same key adds it again: nothing remembers it.
  - An item that is on the list, by the app or a person, to buy or on its way, gives `already-on-list`. An unknown, removed or foreign item gives 404 `item-not-found`.
  - Both or neither of `itemId` and `text`, an empty text, and 81 characters give `invalid-entry` with the field; 80 emoji are accepted.
  - The 201st entry added by people gives `too-many-entries`. Entries of the app and finished ones do not count.
  - Removing: 204. A low item gives `entry-is-low`, an order `entry-is-ordered`, a finished entry `entry-is-done`, an unknown or foreign one 404.
  - A person's entry stays when its item becomes low and when it no longer is.
  - **At the same moment:** a person adds an item while another transaction makes it low: one entry, and `already-on-list`.
  - The list has no finished entries, and one query loads it whatever its length.
- [ ] **Step 3:** `just test-java` → FAIL. **Step 4: Implement. Step 5:** `just lint-java test-java` → PASS. **Commit** `feat(backend): see the to buy list and add to it`

### Task 4: Ordered, arrived, bought, put back

**Files:** modify `ManageShoppingList`, `ShoppingListService`, `EntryStore`, `ChangeService`, `ItemChangeStore`, `ItemChange` (`entryId`), the contract (`ChangeType`: BOUGHT, ARRIVED), `ShoppingListApiIntegrationTest`, `ChangesApiIntegrationTest`.

| From | To | Effect |
|---|---|---|
| TO_BUY | ORDERED | quantity, who and when |
| TO_BUY | DONE | BOUGHT |
| ORDERED | DONE | ARRIVED |
| ORDERED | TO_BUY | quantity, who and when are gone; decision 2 |
| ORDERED | ORDERED | a new quantity, still ordered by the first person |
| TO_BUY | TO_BUY | nothing |
| DONE | any | 409 `entry-is-done` |

- [ ] **Step 1: Write the failing tests.**
  - Each row of the table. An outdated version gives 409 `version-conflict` before anything else is checked.
  - Ordering keeps the entry when the item is no longer low, and `[-]` until it is low again adds no second one.
  - 1 of minimum 2, ordered 8, arrived 8: amount 9, one ARRIVED change with +8 and 9, no mark, no open entry. Only 6 arrive: 7, and the order is finished.
  - 1 of minimum 4, ordered 1, arrived: amount 2 and a new entry of the app. Undoing gives 1 and the order on its way, as it was ordered, and no second entry.
  - Undoing "Arrived" after a person added the item again, or ordered it again: only the amount changes.
  - Undoing "Bought": a person's entry comes back; for a low item there is one of the app.
  - Text: ordered, arrived and bought without a number; no change is recorded.
  - Between ordering and arriving: counting stopped → arrives without a new amount; counting started → 400 `quantity` without a number, and works with one; renamed → the new name; removed → 404 `entry-not-found`.
  - 9999 is the most: 400 `quantity`, and the entry stays as it was.
  - An entry that came back and was put back can be removed.
  - **At the same moment:** two order the same entry: one 200, one 409. Two let the same order arrive: the amount goes up once. One arrives while another uses the item: both count. No deadlock when a rename of the item, a tap and an arrival meet.
  - The sum of changes equals the amount, also with BOUGHT, ARRIVED and their undos.
- [ ] **Step 2:** `just test-java` → FAIL.
- [ ] **Step 3: Implement.** `change`: check access, read the item id, lock the item, lock the entry, compare the version, apply, `LowItems.check`. Undo reopens the entry, if `reopens`, before `LowItems.check`. The entry of the app is deleted and flushed before that: Hibernate writes updates before deletes, and the unique index would refuse it.
- [ ] **Step 4:** `just lint-java test-java` → PASS. **Commit** `feat(backend): order things and let them arrive`

### Task 5: How many things to buy

**Files:** create `ToBuyCounts.java`; modify `HouseholdSummary`, `HouseholdService`, `HouseholdsController`, `ShoppingListService`, `EntryStore`, the contract, `HouseholdsApiIntegrationTest`.

```java
/** Published by households, implemented by the module that keeps the list. */
@NamedInterface("counts")
public interface ToBuyCounts {
  /** Households without anything to buy may be missing. */
  Map<UUID, Integer> toBuy(Set<UUID> householdIds);
}
```

- [ ] **Step 1: Write the failing tests.** `GET /api/households` returns `toBuy` for each household: 2 for two entries to buy and one on its way, 0 for an empty one, and only the caller's households. Its number of queries does not grow with the number of households.
- [ ] **Step 2:** `just test-java` → FAIL. **Step 3: Implement.** `ArchitectureTest` stays as it is: `inventory` depends on `households`, not the other way round.
- [ ] **Step 4:** `just lint-java test-java` → PASS. **Commit** `feat(backend): say how many things a household has to buy`

### Task 6: The tab "To buy"

**Files:** create `ToBuy.tsx`, `AddEntry.tsx`, `EntryRow.tsx`, `entryText.ts` and tests; modify `HouseholdPage.tsx`, `inventoryCalls.ts`, `useBackAfterChange.ts`, `problems.ts`, `styles.css`.

**Produces:** route `/households/:id/to-buy`, also where a household opens; `loaded.entries(householdId)`; `useEntries(householdId)`. `refreshAfterChange` reloads the entries too.

- [ ] **Step 1: Write the failing tests.** `entryText`, word for word:

| Entry | Text |
|---|---|
| 1 of minimum 2, also when marked | "1 left, minimum 2" |
| marked, with enough or not counted | "running low" |
| not low | "added by Ben" |
| ordered 8 yesterday; without a number, today; 3 days ago | "8, ordered by Anna, yesterday"; "ordered by Anna, today"; "8, ordered by Anna, 3 days ago" |

  - The tab stands first and shows the number of things to buy, "To buy 3", and no number for 0. The number is new after a tap on `[-]` in "Items".
  - "To buy" is sorted by name; "On its way" starts with the oldest order and is missing when there is none. Items link to their page, texts do not.
  - Nothing at all: "Nothing to buy." Loading and failure are shown in words.
  - Adding: typing "pap" offers "Toilet paper"; choosing it adds the item. "toilet  PAPER" and Enter also adds the item. "Birthday candles" adds the text. An item that is already on the list says so and is not sent. Afterwards the field is empty and has the keyboard. A repeat after no answer has the same key.
  - `[x]` is named "Remove Birthday candles" and appears only when `removable`. The keyboard then goes to the field.
  - A VIEWER sees both parts, and no field and no button.
- [ ] **Step 2:** `just test-web` → FAIL. **Step 3: Implement.** Offer at most 5 items. `comparable` moves from `Items.tsx` to a file of its own.
- [ ] **Step 4:** `just lint-web test-web` → PASS. **Commit** `feat(web): see what to buy, and add to it`

### Task 7: Order, buy and arrive with a tap

**Files:** create `useEntryPatch.ts` and tests; modify `ToBuy.tsx`, `EntryRow.tsx`, `useTap.ts`, `changeText.ts`, `problems.ts`.

- [ ] **Step 1: Write the failing tests.**
  - "Ordered", "Bought" and "Arrived" on a counted item open a field "How many?" with the suggested number, selected, so that typing replaces it. The same word confirms, and "Cancel" returns the keyboard to the button. Only one row is open at a time.
  - Not counted, or free text: one tap sends it. "Put back" always takes one.
  - What is not a whole number from 1 to 9999 is refused next to the field.
  - After "Arrived": "8 Toilet paper arrived, 9 left." with "Undo", which sends `UNDO` for `changeId` and shows the order on its way again. "Bought" says "Bought 8 Toilet paper, 9 left."; a text says "Bought Birthday candles." without "Undo".
  - Two quick taps send one request.
  - After `version-conflict` the list is new, and the message says "Anna has already ordered this." if the entry is on its way, "This is no longer on the list." if it is gone or `entry-not-found`, and otherwise the usual words.
  - The list reloading does not close an open field or change what was typed in it. It closes when its entry is gone.
  - "Everything arrived" sends one request for each order, one after the other, with its ordered quantity. "Everything arrived." when all worked. If some failed, it goes on, those stay, and the message names them: "Still on its way: Dish soap." A counted item without a number is not sent and is named too. When the server cannot be reached, it stops, reloads and says so. Two quick taps send each once.
  - `changeText`: "Anna bought 8 Toilet paper, 9 left"; "Anna bought Olive oil"; "Anna received 8 Toilet paper, 9 left"; "Anna received Olive oil".
- [ ] **Step 2:** `just test-web` → FAIL. **Step 3: Implement.** Undo goes through `useTap`, whose `undo` then needs only the change's id, item id and item name.
- [ ] **Step 4:** `just lint-web test-web` → PASS. **Commit** `feat(web): order, buy and let things arrive`

### Task 8: The item page and the home page

**Files:** modify `ItemPage.tsx`, `Home.tsx`, their tests, `styles.css`.

- [ ] **Step 1: Write the failing tests.**
  - The item page has "Add to list". For an item on the list, everyone sees "To buy" or "On its way: 8, ordered by Anna, yesterday" in its place, with a link to the tab.
  - Removing an item that is on the list asks "Remove Toilet paper? It also disappears from the list."
  - The home page shows "3 to buy" next to a household and nothing for 0. It reloads when the browser tab comes back, which it does not do today.
- [ ] **Step 2:** `just test-web` → FAIL. **Step 3: Implement.** `Home` reads through TanStack Query.
- [ ] **Step 4:** `just lint-web test-web` → PASS. **Commit** `feat(web): show on the home page what a household has to buy`

### Task 9: The gate in a real browser, and the instructions

**Files:** modify `e2e/test_inventory.py`, `e2e/test_gate.py`, `e2e/screens.py`, `add-endpoint/SKILL.md`, `backend/AGENTS.md`, `web/AGENTS.md`, `README.md`.

- [ ] **Step 1: Write the tests**, at 360 px.
  - `test_household_does_not_run_out`, the gate of spec 1: Anna adds "Toilet paper" with 2 of minimum 2. Ben taps `[-]`, and it is under "To buy". Anna orders 8. Ben sees "8, ordered by Anna", and taps "Arrived": 9. The activity names both. Ben undoes the arrival, and the order is on its way again. The home page shows the right number throughout.
  - Two people have the list open: Ben orders what Anna has just ordered, and reads that.
  - The viewer opens the list, finds no field and no button, and gets 403 for `POST` and `PATCH`.
  - The full household: 1000 low items and 200 texts of 80 characters show within 2 seconds, and no page is wider than the screen, also with a field open.
  - Existing tests that expect a household to open on "Items" open that tab first.
- [ ] **Step 2:** Prove that each new test can fail: leave out the upkeep after a tap, the reopening on undo, the message after a conflict, and give the viewer the role MEMBER. Record the results in the ledger.
- [ ] **Step 3:** `backend/AGENTS.md` and `add-endpoint` get the third lock and `LowItems.check` after every change of an item; `backend/AGENTS.md` also `ToBuyCounts`. `web/AGENTS.md` gets `useEntryPatch`. The README says that the list works, and "Try it" follows the gate.
- [ ] **Step 4:** `just lint test` → PASS. **Commit** `test: a household that does not run out, in a real browser` and `docs: how the to buy list works`

---

## Not in this step

The first deployment and Keycloak's 24-hour link (step 4); deleting a household (step 5); several lists, shops and prices; the small problems left open in step 2.

## Finish

Whole-branch review by a fresh reviewer with the Review Focus above, one fix pass, `prepare-pr`, then the pull request.
