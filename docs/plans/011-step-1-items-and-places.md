# Phase 1, Step 1: Items and Places Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Members add, change, find and remove the items of a household and label them with places. A viewer sees everything and changes nothing.

**Architecture:** A new Java module `inventory` with the ports and adapters of ADR 6. It asks `households` what a person may do through one published port. The web app gets household tabs and a feature `inventory`, which reads through TanStack Query. Amounts are set when an item is added; changing them is step 2.

**Tech Stack:** as today, plus `@tanstack/react-query` 5 (named in the high-level design, section 10): the newest version that is at least 7 days old when it is added.

**Spec:** [docs/specs/002-core-domain.md](../specs/002-core-domain.md), sections 2.1, 2.2, 2.6, 2.9 and 3.2 to 3.4.

## Decisions for approval

1. **"Items" is the first tab for now.** The spec shows "To buy" first, but that arrives in step 3. `/households/{id}` leads to the first tab, so links do not change then.
2. **Every added item writes a change `ADDED` from the start**, and every removed one `REMOVED`, although the activity comes in step 2. Otherwise the first amounts would have no author.
3. **`place` gets two more columns than the spec lists:** `version` and `idempotency key`, because section 3.4 asks both of every `PATCH` and `POST`. Section 3.2 is corrected in Task 2.
4. **Adding, renaming or removing items and places locks the household first**, as changes to members do. Names, limits and repeated requests then need no special cases. Taps in step 2 will lock only their item.
5. **The rules for names move to a small module `text`**, used by `households` and `inventory`: stripping invisible characters and counting as people do. It has no ports, like `security`.
6. **All items are loaded at once**, at most 1000, and the browser searches and filters them.

## Global Constraints

- Branch `phase-1/step-1-items`. Commits follow Conventional Commits and have no `Co-Authored-By` line for an AI tool.
- Item and place names: 1 to 80 characters as people see them, one line, unique in the household without regard to case. Unit: up to 20 characters. Amount and minimum: 0 to 9999, minimum preset to 2.
- Limits: 1000 items and 50 places in a household.
- Low: the amount is below the minimum. An item without an amount is not low in this step.
- A non-member gets 404 `household-not-found`; a viewer who changes something gets 403 `not-allowed`.
- Paths name things. `POST` needs an `Idempotency-Key` header (a UUID) and answers 201 with `Location`. `PATCH` carries `version`; an outdated one gets 409 `version-conflict`.
- JPQL or method names only, never SQL. Logs carry ids and field names, never names.
- Everything works from 360 px wide.

## Review Focus

1. **The same name written differently** (" Milk", "MILK", an emoji): spaces and case never make a second item, and 80 emoji fit. → Task 3
2. **A lost answer:** adding is repeated with the same key and creates one item; when the person changed the form in between, the new content is saved and not the first answer shown. → Tasks 3 and 5
3. **A place removed while somebody edits an item that has it:** the edit is refused in words and nothing typed is lost. → Tasks 3 and 5
4. **An id from another household**, for an item or a place: the same answer as for an unknown id. → Tasks 2 and 3
5. **A full household on a phone:** 1000 items with 80-character names at 360 px scroll and filter without a visible delay or sideways scrolling. → Task 7

## File Structure

```text
backend/src/main/java/dev/homestock
├── text/VisibleText.java
├── households
│   ├── application/port/in/HouseholdAccess.java     published
│   ├── application/service/HouseholdAccessService.java
│   └── adapter/in/web/CommonProblems.java           for the controllers of all modules
└── inventory
    ├── domain/model        Item, ItemDetails, ItemChanges, NewItem, Place
    ├── domain/enums        ChangeKind (ADDED, REMOVED)
    ├── domain/exception    InvalidItemException, InvalidPlaceException, ItemNotFoundException,
    │                       PlaceNotFoundException, NameTakenException, TooManyException,
    │                       VersionConflictException
    ├── application         ManageItems, ManagePlaces, ItemStore, PlaceStore, ItemChangeStore,
    │                       ItemService, PlaceService
    └── adapter             in.web: ItemsController, PlacesController, InventoryProblems
                            out.persistence: one adapter, entity and repository per table
web/src
├── shared/queries.ts                                query client, unwrap()
├── features/households/HouseholdPage.tsx            heading, tabs, nested routes
├── features/households/HouseholdSettings.tsx        what the page shows today
└── features/inventory                               Items, ItemPage, ItemForm, NewItemPage, Places,
                                                     inventoryCalls.ts
```

---

### Task 1: What modules share

**Files:** create `text/VisibleText.java`, `HouseholdAccess.java`, `HouseholdAccessService.java`, `CommonProblems.java`; modify `HouseholdDetails.java`, `HouseholdProblems.java`, `Action.java`, `Permissions.java`, `ArchitectureTest.java`, `backend/AGENTS.md`. Move the test helper `TestApi` to `dev.homestock` and make it public.

**Produces:**

```java
public final class VisibleText {
  public static String strip(String text);      // both ends, also zero-width and non-breaking
  public static int length(String text);        // as people see it
  public static boolean isOneLine(String text); // no control characters
}

@NamedInterface("access")
public interface HouseholdAccess {
  /** Throws HouseholdNotFoundException when the user is not a member. */
  void requireMember(UUID userId, UUID householdId);
  /** Locks the household until the transaction ends, then checks the role. */
  void requireMayChangeItems(UUID userId, UUID householdId);
}
```

- [ ] **Step 1: Write the failing tests.** `VisibleTextTest`: `strip("\u200b Milk\u00a0")` is `"Milk"`; `length("👨‍👩‍👧❤️")` is 2; `isOneLine("a\nb")` is false. `PermissionsTest`: `CHANGE_ITEMS` is false for VIEWER and true for MEMBER, ADMIN and OWNER. `HouseholdAccessIntegrationTest`: a stranger and an unknown household give `HouseholdNotFoundException` from both methods, a viewer gives `NotAllowedException` from the second only, and a member passes both.
- [ ] **Step 2:** `./gradlew :backend:test` → FAIL: the names do not exist.
- [ ] **Step 3: Implement.** Move the three functions out of `HouseholdDetails` unchanged. `Action.CHANGE_ITEMS("changing items and places")`. `requireMayChangeItems` calls `HouseholdStore.lock` before it reads the role. Move the handlers for `HouseholdNotFoundException`, `NotAllowedException`, an id that is not a UUID and an unreadable request from `HouseholdProblems` to `CommonProblems`, a `@RestControllerAdvice` without a package; it also answers a missing required header with 400 `invalid-request`. `ArchitectureTest` allows `dev.homestock.text` as a place, and the domain may use it.
- [ ] **Step 4:** `just lint-java test-java` → PASS. The existing household tests pass unchanged.
- [ ] **Step 5: Commit** `refactor(backend): share access checks and name rules with other modules`

### Task 2: Places

**Files:** create `V5__place.sql`, the place classes of `inventory`, `PlacePersistenceIntegrationTest`, `PlacesApiIntegrationTest`, `PlaceTest`; modify `contracts/openapi.yaml`, spec section 3.2.

**Consumes:** `HouseholdAccess`, `VisibleText`. **Produces:** `ManagePlaces { List<Place> list; Place add(user, household, key, name); Place rename(user, household, place, version, name); void remove(user, household, place) }`, `Place(UUID id, String name, long version)`.

**Contract** (tag `places`): `listPlaces`, `addPlace` (`NewPlace {name}`), `renamePlace` (`PlaceChanges {version, name}`), `removePlace`. `Place {id, name, version}`.

- [ ] **Step 1: Contract**, then controller methods that throw `UnsupportedOperationException`. `just test-fast-tooling` → PASS.
- [ ] **Step 2: Write the failing tests.**
  - Table: the database refuses a second "bathroom" next to "Bathroom" in one household, and accepts it in another.
  - API: viewer 403 for add, rename and remove; non-member 404 with the same body as an unknown household; no token 401; no key 400 `invalid-request`.
  - Added places come back sorted by name without regard to case. `""` and 81 characters give 400 `invalid-place` with field `name`; `" BATHROOM "` gives 409 `name-taken`; the 51st gives 409 `too-many-places`.
  - The same key twice, also at the same moment, gives one place and the same answer. Renaming to its own name in other case works. An outdated version gives 409 `version-conflict`.
  - A place of another household gives 404 `place-not-found`, as an unknown one does.
- [ ] **Step 3:** `just test-java` → FAIL: "Not built yet" and a missing table.
- [ ] **Step 4: Implement.** `place(id, household_id, name, version, idempotency_key, created_at)`; unique `(household_id, lower(name))` and `(household_id, idempotency_key)`. `add` locks, looks for the key, then checks the limit and the name.
- [ ] **Step 5:** `just lint-java test-java` → PASS. **Commit** `feat(backend): places of a household`

### Task 3: Items

**Files:** create `V6__item.sql`, the item classes of `inventory`, `ItemDetailsTest`, `ItemPersistenceIntegrationTest`, `ItemsApiIntegrationTest`; modify the contract and `Place`.

**Produces:** `ManageItems { List<Item> list; Item get; Item add(user, household, key, NewItem); Item change(user, household, item, version, ItemChanges); void remove(user, household, item) }`.

**Contract** (tag `items`): `listItems`, `addItem`, `getItem`, `changeItem`, `removeItem`.

| Schema | Fields |
|---|---|
| `Item` | id, name, unit?, amount? (missing: not counted), minimum, low, placeIds, version |
| `NewItem` | name, unit?, amount?, minimum? (2), placeIds? |
| `ItemChanges` | version, name?, unit? (`""` removes it), minimum?, placeIds? |
| `Place` | now also `itemCount` |

- [ ] **Step 1: Contract** and empty controller methods.
- [ ] **Step 2: Write the failing tests.**
  - `ItemDetailsTest`: amounts and minimums −1 and 10000 are refused with their field, 0 and 9999 pass; a unit of 21 characters is refused; 80 emoji are a valid name; low is true for amount 1 with minimum 2, false for 2 with 2, false for 0 with 0, and false without an amount.
  - Table: refuses a negative amount, two current items with the same name in other case, and an unknown change kind; accepts the name of a removed item.
  - API: the same access cases as for places. Adding with defaults gives minimum 2 and no places. `"Milk"`, `" milk "` and `"MILK"` are the same name: 409 `name-taken`. An amount of 2.5 gives 400. The 1001st item gives 409 `too-many-items`; prepare the 1000 with `JdbcClient`.
  - The same key twice, also at the same moment, gives one item and one `ADDED` change with the amount and the person.
  - A place that is unknown, removed or from another household gives 400 `invalid-item` with field `placeIds`, and the item stays as it was.
  - Changing the name keeps the places. A change that changes nothing keeps the version.
  - Removing gives 204, and then 404 `item-not-found` for `GET`, `PATCH` and `DELETE`. Its name can be used again, and a `REMOVED` change stays.
  - Removing a place takes it off its items and leaves their versions; `itemCount` counts current items only.
- [ ] **Step 3:** `just test-java` → FAIL.
- [ ] **Step 4: Implement.** Tables `item`, `item_place` and `item_change` as in spec 3.2, without the columns that steps 2 and 3 bring (`marked low`, `mark set or removed`, `undoes`, `entry id`). Unique `(household_id, lower(name)) where removed_at is null`; the key is unique in `item_change` for each household. Load the places of all items in one query, not one for each item.
- [ ] **Step 5:** `just lint-java test-java` → PASS. **Commit** `feat(backend): items with places and a first amount`

### Task 4: Household tabs

**Files:** create `HouseholdSettings.tsx`, `shared/queries.ts`; modify `HouseholdPage.tsx`, `App.tsx`, `styles.css`, `eslint.config.js`, `package.json`, `web/AGENTS.md`, `e2e/test_gate.py`, `e2e/test_screens.py`.

**Produces:** routes `/households/:id/items`, `/items/new`, `/items/:itemId`, `/places` and `/settings` below `HouseholdPage`; `unwrap<T>(result: Result<T>): T`, which throws `ProblemError` with its `problem`; `queryClient` without retries.

- [ ] **Step 1: Write the failing tests** in `HouseholdPage.test.tsx`: `/households/{id}` leads to the tab "Items"; the tabs are links in a `nav` named "Household", and the current one has `aria-current="page"`; "Settings" shows what the page shows today; an unknown household shows today's message and no tabs. Existing tests move to `/settings` with their assertions unchanged.
- [ ] **Step 2:** `just test-web` → FAIL. **Step 3: Implement.** Lint allows `households` to use `inventory`. In e2e, members are looked up on "Settings"; accepting an invitation ends on the first tab.
- [ ] **Step 4:** `just lint-web test-web`, then `just test-e2e` → PASS. **Commit** `feat(web): tabs for a household`

### Task 5: Items in the web app

**Files:** create `Items.tsx`, `ItemForm.tsx`, `NewItemPage.tsx`, `ItemPage.tsx`, `inventoryCalls.ts` and their tests; modify `permissions.ts` (`mayChangeItems`), `problems.ts`.

- [ ] **Step 1: Write the failing tests.**
  - `Items`: shows amount with unit, places and "low"; "not counted" without an amount. Search finds "milk" in "Oat Milk". Filters by place and by "Low only", also together; says "Nothing found." or, for an empty household, "No items yet." VIEWER sees no "Add item"; the other roles do.
  - `ItemForm`: minimum is preset to 2; "Count this item" off hides the amount; an empty name is refused before sending; a problem appears next to its field. "New place" adds a place and selects it.
  - The first send and a repeat after "unreachable" carry the same key; after a field was changed, a new key.
  - 409 `name-taken` appears next to the name. A place that is gone: "One of the places no longer exists.", the places are loaded again, and what was typed stays.
  - `ItemPage`: edit sends only changed fields with the version; `version-conflict` says that somebody changed the item. "Remove" asks first, then leads back to the list. An item that is gone: "This item no longer exists."
  - Coming back to the browser tab loads the list again and does not touch an open form.
- [ ] **Step 2:** `just test-web` → FAIL. **Step 3: Implement.** After each change, invalidate the queries of items and places. The words for `version-conflict` no longer name the household only.
- [ ] **Step 4:** `just lint-web test-web` → PASS. **Commit** `feat(web): add, find and change items`

### Task 6: Places in the web app

**Files:** create `Places.tsx`, `Places.test.tsx`; modify `Items.tsx` (link "Places").

- [ ] **Step 1: Write the failing tests.** The list shows each place and how many items it has. Add, rename in place, and remove after "Remove Bathroom? 3 items lose this label." Focus goes where it does in `Members`. VIEWER sees names without controls. `name-taken` and `too-many-places` are shown in words.
- [ ] **Step 2:** `just test-web` → FAIL. **Step 3: Implement. Step 4:** `just lint-web test-web` → PASS. **Commit** `feat(web): manage places`

### Task 7: In a real browser, and the instructions

**Files:** create `e2e/test_inventory.py`; modify `e2e/screens.py` (`add_item`, `open_tab`), `add-endpoint/SKILL.md`, `backend/AGENTS.md`, `README.md`.

- [ ] **Step 1: Write the tests.** `test_member_adds_and_finds_items`: at 360 px, Ben as MEMBER adds "Toilet paper", 8 rolls, with the new place "Bathroom", and "Dish soap" with amount 1; the filter "Low only" shows only the soap, and the place shows only the paper; Anna sees both. `test_viewer_only_sees_items`: a viewer sees both and no control, and `POST` from the page gives 403 `not-allowed`. `test_a_full_household_on_a_phone`: 1000 items with 80-character names; the page is not wider than the screen, and the list is filtered within 1 second of typing.
- [ ] **Step 2:** Prove that each can fail: give the viewer the role MEMBER, leave the place out, and remove the line wrapping. Record the results in the ledger.
- [ ] **Step 3:** Add the API conventions of spec 3.4 to `add-endpoint`: things in paths, `Idempotency-Key`, `version`, and `HouseholdAccess` for a module other than `households`. Add both modules to `backend/AGENTS.md`. The README says that items and places work.
- [ ] **Step 4:** `just lint test` → PASS. **Commit** `test: items and places in a real browser` and `docs: API conventions of phase 1`

---

## Not in this step

Changing an amount, "running low", activity and undo (step 2); the list (step 3); deleting a household (step 5).

## Finish

Whole-branch review by a fresh reviewer with the Review Focus above, one fix pass, `prepare-pr`, then the pull request.
