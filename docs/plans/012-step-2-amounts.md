# Phase 1, Step 2: Amounts Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Members use an item with one tap, correct its amount, mark it "running low" and undo a change. Everyone in the household sees who did what.

**Architecture:** Every change of an amount or of the mark writes the item and one row in `item_change`, in one transaction that locks the item first. A second feature in the module `inventory`, `RecordChanges`, holds using, undoing and the activity. Correcting and marking stay part of changing an item. The web app gets the tab "Activity", `[-]` on each counted item, and an item page made of actions.

**Tech Stack:** as today, nothing new.

**Spec:** [docs/specs/002-core-domain.md](../specs/002-core-domain.md), sections 2.1, 2.3, 2.5, 2.6, 2.9 and 3.1 to 3.4.

## Decisions for approval

1. **Not counting any more is `"counted": false`**, not `"amount": null` as in spec 3.4. Our generated Java cannot tell a `null` from a field that was not sent. Sending an amount starts counting.
2. **A change also records whether it started or stopped counting**, in one more column, `counting`. Undoing the start of counting must lead back to "not counted", and the numbers alone do not show that.
3. **An undo is refused when it no longer makes sense**, with `cannot-undo`: the amount would leave 0 to 9999, the item is not counted any more (or is counted again), or the mark was already changed back. Spec 2.3 names only the first.
4. **The item page shows actions, and editing moves to its own page**, `/items/{id}/edit`, as the sketch in spec 2.9 has it. Marking "running low" counts the version up, so a form on the same page would conflict with the person's own tap.
5. **The item page shows what happened to this item last, each change with "Undo".** That is where undo is offered after correcting or marking. After `[-]` in the list, a message offers it: "Used 1 Toilet paper, 7 left. [Undo]".
6. **Activity shows times in the time zone of the person's browser**, and an item under its current name.

Decisions 1 to 3 correct the spec in Tasks 1 and 2. The high-level design does not change.

## Global Constraints

- Branch `phase-1/step-2-amounts`. Commits follow Conventional Commits and have no `Co-Authored-By` line for an AI tool.
- Amounts are whole numbers from 0 to 9999. An item is low when its amount is below its minimum, or when it is marked, counted or not.
- A tap does not count the version of the item up. Name, unit, minimum, places and the mark do.
- The amount always equals the sum of `amount_difference` of its changes. Starting to count is a change from 0, stopping is a change to 0.
- `POST /changes` needs an `Idempotency-Key` and answers 201 with `Location`. The same key again answers with the first change, even if the item was removed since.
- Everyone sees the activity. Everyone except a VIEWER changes amounts, also undoing what others did. A non-member gets 404 `household-not-found`.
- **Locks:** a tap and an undo lock only the item. Changing or removing an item locks the household, then the item. Never the other way round, and never read an item before locking it: Hibernate would return the old one.
- JPQL or method names only, never SQL. Logs carry ids and field names, never names.
- Everything works from 360 px wide.

## Review Focus

1. **A tap while somebody saves the name of the same item:** the tap is not overwritten by the old amount. → Task 2
2. **The answer to a tap gets lost, and the person taps again:** it counts once if the amount on the screen is still the old one, and twice if the list has shown the new one meanwhile. → Task 5
3. **Several quick taps on a slow phone:** every tap counts, in order, and the amount never jumps back. → Task 5
4. **Undo after other changes:** 8, corrected to 5, one used, correction undone gives 7. → Tasks 1 and 3
5. **An item that was renamed, removed, or changed by someone who left the household:** the activity still reads well and offers no undo or link that must fail. → Tasks 3 and 6

## File Structure

```text
backend/src/main/java/dev/homestock/inventory
├── domain/model        ItemChange, Effect, ChangePage; changed: Item, ItemChanges
├── domain/enums        ChangeKind: + USED, CORRECTED, RUNNING_LOW, UNDO
├── domain/policy       Effects                        what each change does to an item
├── domain/exception    NoneLeftException, NotCountedException, AlreadyUndoneException,
│                       CannotUndoException, ChangeNotFoundException, InvalidChangeException
├── application         RecordChanges, ChangeService; changed: ItemStore, ItemChangeStore, ItemService
└── adapter             in.web: ChangesController; out.persistence: ActorEntity (reads app_user)
backend/src/main/resources/db/migration/V7__item_amounts.sql
web/src/features/inventory
├── Activity.tsx, ChangeList.tsx, changeText.ts        the tab, one list, its sentences
├── UseOne.tsx, useTap.ts                              [-] and the taps behind it
├── CorrectAmount.tsx, EditItemPage.tsx
└── changed: Items.tsx, ItemPage.tsx, inventoryCalls.ts
docs/adr/0007-an-amount-and-a-record-of-every-change.md
```

---

### Task 1: What a change does to an item

**Files:** create `Effect.java`, `Effects.java`, the exceptions, `EffectsTest.java`; modify `ChangeKind.java`, `Item.java`, `Action.java`, `Permissions.java`, `HouseholdAccess.java`, `HouseholdAccessService.java`, their tests, spec 2.3.

**Produces:**

```java
/** What one change did. Null: did not touch it. counting: true started, false stopped. */
public record Effect(
    @Nullable Integer difference, @Nullable Boolean counting, @Nullable Boolean runningLow) {}

public final class Effects {
  static Effect use(Item item, int quantity);          // NotCounted, NoneLeft
  static @Nullable Effect correct(Item item, int amount);   // null: nothing changes
  static @Nullable Effect stopCounting(Item item);
  static @Nullable Effect mark(Item item, boolean runningLow);
  static Effect undo(Item item, ChangeKind kind, Effect effect);  // CannotUndo
}

// Item gets runningLow, and:
public Item after(Effect effect);

// HouseholdAccess, without a lock:
void requireMayChangeAmounts(UUID userId, UUID householdId);
```

- [ ] **Step 1: Write the failing tests.** `EffectsTest`, each line one case:

| Item | Change | Expected |
|---|---|---|
| 8 | use 1 | difference −1, then 7 |
| 0 | use 1 | `NoneLeftException` |
| not counted | use 1 | `NotCountedException` |
| 8 | correct to 5; to 8 | −3; null |
| not counted | correct to 5; to 0 | +5; 0; both `counting` true |
| 7 | stop counting | −7, `counting` false, then not counted |
| 4, was 8 → 5 → used 1 | undo the correction (−3) | +3, then 7 |
| 9999 | undo use 1 | `CannotUndoException` |
| 1 | undo a correction of +3 | `CannotUndoException` |
| 4, started with 5 | undo the start | −4, `counting` false |
| not counted, stopped at 7 | undo the stop | +7, `counting` true |
| not counted | undo use 1, or undo a start | `CannotUndoException` |
| 5, counted again | undo an earlier stop | `CannotUndoException` |
| marked | undo the mark | `runningLow` false |
| not marked | undo the mark | `CannotUndoException` |
| any | undo ADDED, REMOVED or UNDO | `CannotUndoException` |

  Low: true for a marked item with 9 of minimum 2, and for a marked item that is not counted. `PermissionsTest`: `CHANGE_AMOUNTS` is false for VIEWER and true for the others. `HouseholdAccessIntegrationTest`: the new method refuses like `requireMayChangeItems`, and passes while another transaction holds the lock of the household.
- [ ] **Step 2:** `./gradlew :backend:test` → FAIL: the names do not exist.
- [ ] **Step 3: Implement.** Pure functions, no Spring. `Action.CHANGE_AMOUNTS("changing amounts")`. Spec 2.3 gets the two other reasons to refuse an undo.
- [ ] **Step 4:** `just lint-java test-java` → PASS. **Commit** `feat(backend): rules for changing amounts and undoing it`

### Task 2: Correct and mark an item

**Files:** create `V7__item_amounts.sql`; modify the contract, `ItemChanges`, `ItemStore`, `ItemChangeStore`, `ItemService`, `ItemEntity`, `ItemChangeEntity`, `ItemsController`, `ItemsApiIntegrationTest`, spec 3.2 and 3.4.

**Consumes:** `Effects`. **Produces:** `ItemStore.lock(household, item): Optional<Item>`, `ItemStore.apply(itemId, Effect): Item`, `ItemChangeStore.record(household, Item after, ChangeKind, Effect, user)`.

**Contract:** `Item` gets `runningLow`; `low` is "below the minimum, or marked". `ItemChanges` gets `amount?`, `counted?` and `runningLow?`.

- [ ] **Step 1: Contract.** `just test-fast-tooling` → PASS.
- [ ] **Step 2: Write the failing tests.**
  - Correcting 8 to 5 writes one `CORRECTED` change with −3 and 5, and keeps the version. Correcting to the same number writes nothing.
  - `counted: false` stops counting; an amount starts it. `counted: false` with an amount gives 400 `invalid-item`, field `amount`. `counted: true` without an amount gives the same for an item that is not counted, and changes nothing for a counted one. −1 and 10000 are refused with their field.
  - Marking writes `RUNNING_LOW` with true and counts the version up; marking twice writes one change; taking it away writes false.
  - Name, amount and mark in one request: all or nothing. A name that is taken leaves the amount and the changes as they were.
  - An outdated version gives 409 also for an amount alone.
  - **At the same moment:** another transaction holds the item's row and lowers its amount; a rename waits, and afterwards both the new name and the lower amount are there. Removing waits in the same way, and `REMOVED` has the lower amount.
  - Table: refuses an unknown kind, and a second change with the same `undoes`.
- [ ] **Step 3:** `just test-java` → FAIL.
- [ ] **Step 4: Implement.** `item.running_low boolean not null default false`. `item_change` gets `running_low boolean`, `counting boolean`, `undoes uuid unique references item_change`, the new kinds, and an index on `(household_id, id)`. `amount` in `ItemEntity` is `@OptimisticLock(excluded = true)`. `change` and `remove` call `lock` in place of `find`.
- [ ] **Step 5:** `just lint-java test-java` → PASS. **Commit** `feat(backend): correct an amount and mark an item as running low`

### Task 3: Used one, undo and the activity

**Files:** create `RecordChanges.java`, `ChangeService.java`, `ChangesController.java`, `ItemChange.java`, `ChangePage.java`, `ActorEntity.java`, `ChangesApiIntegrationTest`; modify the contract, `ItemChangeStore` and its adapter, `InventoryProblems`.

**Produces:**

```java
public interface RecordChanges {
  ItemChange use(UUID userId, UUID householdId, UUID key, UUID itemId, int quantity);
  ItemChange undo(UUID userId, UUID householdId, UUID key, UUID changeId);
  ItemChange get(UUID userId, UUID householdId, UUID changeId);
  /** Newest first, 50 at a time. */
  ChangePage list(UUID userId, UUID householdId, @Nullable UUID itemId, @Nullable UUID before);
}
```

**Contract** (tag `changes`): `listChanges` (`?itemId=`, `?before=` the id of the last change seen), `addChange`, `getChange`.

| Schema | Fields |
|---|---|
| `Change` | id, type, itemId, itemName, itemRemoved, userName, at, amountDifference?, amountAfter?, counting?, runningLow?, undoes?, undone, undoable |
| `ChangePage` | changes, more |
| `NewChange` | type (`USED`, `UNDO`), itemId?, quantity? (1), changeId? |

`undoable`: USED, CORRECTED or RUNNING_LOW, not undone, and the item still exists. New codes: 409 `none-left`, `not-counted`, `already-undone`, `cannot-undo`; 404 `change-not-found`; 400 `invalid-change` with `field`.

- [ ] **Step 1: Contract** and controller methods that throw. `just test-fast-tooling` → PASS.
- [ ] **Step 2: Write the failing tests.**
  - Access: viewer 403 for using and undoing, 200 for reading; stranger 404; no token 401; no key 400.
  - Using one of 8 gives 7, keeps the version of the item, and `Location` leads to the change. An unknown, removed or foreign item gives 404 `item-not-found`. `USED` without `itemId`, `UNDO` without `changeId`, and quantity 0 or 10000 give `invalid-change` with the field.
  - **At the same moment:** two people use the last one: one 201, one 409 `none-left`, amount 0. Two use one of 8: 6. Two undo the same change: one 201, one `already-undone`. The same key twice: one change, the same answer.
  - The same key after the item was removed answers with the first change.
  - Anna undoes what Ben used. A change of another household gives 404 `change-not-found`. The undone change says `undone`, and neither it nor the undo is `undoable`.
  - After a mix of every kind of change, also undone ones, the amount of each item equals the sum of its differences.
  - Activity: 51 changes give 50 and `more`; `before` gives the last one; `itemId` gives only that item's. Changes of one item are in the order in which they happened. A renamed item has its new name, a removed one its last name and `itemRemoved`, and a person who left is still named.
- [ ] **Step 3:** `just test-java` → FAIL.
- [ ] **Step 4: Implement.** `use`: check access, look for the key, lock the item, look for the key again, apply, record. `undo` reads only the item id of the change before it locks that item. Sort and page by `id`: uuidv7 is made after the lock, so it follows the real order. One query loads a page with the names of people and items.
- [ ] **Step 5:** `just lint-java test-java` → PASS. **Commit** `feat(backend): use one, undo and see the activity`

### Task 4: ADR 7

**Files:** create `docs/adr/0007-an-amount-and-a-record-of-every-change.md` with the `write-adr` skill.

- [ ] **Step 1:** Record the choice of spec 3.1, its alternatives (only a number; an amount for each place; and computing the amount from the changes each time), and the cost: two places that must agree, held together by the item's lock and a test.
- [ ] **Step 2:** `just test-fast-tooling` → PASS. **Commit** `docs: ADR 7 on the amount and its changes`

### Task 5: Use one from the list

**Files:** create `UseOne.tsx`, `useTap.ts` and tests; modify `Items.tsx`, `inventoryCalls.ts`, `permissions.ts` (`mayChangeAmounts`), `problems.ts`, `styles.css`.

**Produces:** `useTap(householdId): { tap(item: Item): void; last?: Change; failure?: string; undo(): void }`, and `refreshAfterChange(queryClient, householdId)`, which reloads items, the item and changes.

- [ ] **Step 1: Write the failing tests.**
  - `[-]` is a button named "Use one Toilet paper". It is missing for a VIEWER and for an item that is not counted.
  - One tap sends one `USED` with quantity 1. The row shows the new amount at once from the answer, and "low" after the list has loaded again.
  - Three quick taps send three requests, one after the other, with three keys. A list that was asked for before a tap does not bring the old amount back.
  - After "unreachable", the next tap has the same key while the row shows the same amount, and a new key once it shows another one.
  - The message "Used 1 Toilet paper, 7 left." has the role `status` and a button "Undo", which sends `UNDO` and then says "Undone." A newer tap replaces the message.
  - `none-left`: "Nothing is left to use." `already-undone`: "Someone has already undone this." `cannot-undo`: "This can no longer be undone." `not-counted`: "This item is not counted any more." Each reloads the list. If one tap is refused, those that wait behind it are dropped.
- [ ] **Step 2:** `just test-web` → FAIL. **Step 3: Implement.** The button is at least 44 px in both directions and is never disabled, so the keyboard stays on it.
- [ ] **Step 4:** `just lint-web test-web` → PASS. **Commit** `feat(web): use one with a tap, and undo it`

### Task 6: Activity

**Files:** create `Activity.tsx`, `ChangeList.tsx`, `changeText.ts` and tests; modify `HouseholdPage.tsx`, `inventoryCalls.ts`, `styles.css`.

**Produces:** route `/households/:id/activity`; `changeText(change: Change): string`; `ChangeList({ household, changes })`.

- [ ] **Step 1: Write the failing tests.** `changeText`, word for word:

| Change | Text |
|---|---|
| added with 8; not counted | "Anna added Toilet paper, 8 there"; "Anna added Olive oil" |
| used 1 | "Anna used 1 Toilet paper, 7 left" |
| corrected 8 to 5 | "Anna corrected Toilet paper from 8 to 5" |
| started; stopped | "Anna started counting Olive oil, 5 there"; "Anna stopped counting Olive oil" |
| marked; taken away | "Anna marked Olive oil as running low"; "Anna marked Olive oil as not running low" |
| undone | "Anna undid a change of Toilet paper, 8 left"; without an amount, no number |
| removed | "Anna removed Toilet paper" |

  The tab "Activity" stands between "Items" and "Settings". Each entry shows its text and its time, and links to its item unless that was removed. "Undo" appears only when the change is `undoable` and the role allows it; an undone change says "undone". "Show older" appears when there is more, and adds to the list. An empty household says "Nothing has happened yet." Loading and failure are shown in words.
- [ ] **Step 2:** `just test-web` → FAIL. **Step 3: Implement** with `useInfiniteQuery`.
- [ ] **Step 4:** `just lint-web test-web` → PASS. **Commit** `feat(web): what happened in a household`

### Task 7: The item page

**Files:** create `CorrectAmount.tsx`, `EditItemPage.tsx` and tests; modify `ItemPage.tsx` and its tests, `HouseholdPage.tsx` (route `items/:itemId/edit`).

- [ ] **Step 1: Write the failing tests.**
  - The page shows amount, minimum, places and the last changes of this item to everyone. Members also get `[-]`, "Correct", "Running low", "Edit" and "Remove item"; a VIEWER gets no button.
  - "Correct" opens a field with the current amount and "Count this item". It sends the version and `amount`, or `counted: false`, and closes. Something that is not a whole number is refused next to the field, with the keyboard on it. Closing returns the keyboard to "Correct".
  - A marked item offers "Not running low" in place of "Running low".
  - After each change the amount and the changes are new without reloading the page, and "Undo" works on them.
  - Marking and then editing saves without a conflict.
  - "Edit" opens today's form on its own page; saving and going back lead to the item. The tests of the form move there with their assertions unchanged, except where they expect the list after saving.
- [ ] **Step 2:** `just test-web` → FAIL. **Step 3: Implement. Step 4:** `just lint-web test-web` → PASS. **Commit** `feat(web): correct an amount and mark an item on its page`

### Task 8: In a real browser, and the instructions

**Files:** modify `e2e/test_inventory.py`, `e2e/screens.py`, `add-endpoint/SKILL.md`, `backend/AGENTS.md`, `web/AGENTS.md`, `README.md`.

- [ ] **Step 1: Write the tests**, at 360 px. `test_two_people_use_things_up`: Ben uses "Dish soap" from 2 to 1, and it is low. Anna sees "Ben used 1 Dish soap, 1 left" and undoes it, and Ben sees 2 after coming back to the tab. Anna marks "Olive oil", which is not counted, as running low, and "Low only" shows it. `test_viewer_only_sees_items` also opens the activity, finds no button there, and gets 403 for `POST /changes` from the page. `test_a_full_household_on_a_phone`: a tap in a list of 1000 items shows the new amount within 1 second, and no page is wider than the screen.
- [ ] **Step 2:** Prove that each can fail: leave the undo out, give the viewer the role MEMBER, and remove the immediate update of the row. Record the results in the ledger.
- [ ] **Step 3:** `add-endpoint` and `backend/AGENTS.md` get the order of locks and `requireMayChangeAmounts`; `web/AGENTS.md` gets `refreshAfterChange`. The README says that amounts, undo and the activity work, and "Try it" gets one step.
- [ ] **Step 4:** `just lint test` → PASS. **Commit** `test: amounts and activity in a real browser` and `docs: how amounts are changed`

---

## Not in this step

"To buy", ordered, bought, arrived and numbers on the home page (step 3); reaching the app from a phone on the local network; deleting a household (step 5).

## Finish

Whole-branch review by a fresh reviewer with the Review Focus above, one fix pass, `prepare-pr`, then the pull request.
