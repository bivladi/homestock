# Phase 1, Step 5: Finish Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** An owner can delete a household for good, and phase 1 ends with instructions that are true.

**Architecture:** `households` publishes a second output port, `HouseholdContents`, as it does with `ToBuyCounts`. `inventory` implements it and removes its data in the transaction of the deletion. So `households` still does not know `inventory`. The browser asks for the name of the household before it sends `DELETE`.

**Tech Stack:** as today. No new library.

**Spec:** [Phase 1](../specs/002-core-domain.md), sections 2.6, 2.7, 3.3, 3.4 and 4.

## Global Constraints

- Branch `phase-1/step-5-finish`. Commits follow Conventional Commits and have no `Co-Authored-By` line for an AI tool.
- Only an OWNER may delete. A non-member gets 404, as for a household that never existed.
- The typed name is checked in the browser only. It never goes into an address, a request or a log.
- Business data is deleted through JPA: method names or JPQL, no SQL (ADR 5).
- `docs/high-level-design.md` changes only as in "To approve", and only after a yes.
- Nothing here needs a server or costs money.

## Review Focus

1. **Someone taps "used one" while the household is deleted:** no deadlock and no "Something went wrong" from a database error. The tap counts and is deleted too, or gets a 404. → Task 2
2. **The answer to the deletion is lost, and the owner tries again:** the second try gets a 404. The household is gone, so the app says so and goes home. → Task 3
3. **An invitation that is still being emailed, or whose link is opened later:** no endless retries, and the link says that the invitation is no longer valid. → Task 2
4. **Ben has the household open while Anna deletes it:** his next action or reload says in words that it no longer exists. → Task 3
5. **A large household:** 1000 items with 20 changes each are deleted within 5 seconds. → Task 2

## To approve

**Decisions in this plan**

| # | Decision | Alternative |
|---|---|---|
| 1 | Our code deletes the data of each module, through a port | `on delete cascade` in the database: less code, but one wrong `delete` anywhere removes a whole household, and the locks that protect a tap at the same moment are missing |
| 2 | The server does not check the typed name. It protects from a slip of the hand, not from an attacker, who would know the name | Send it along: a name is personal data and would need a body on `DELETE`, which not every proxy passes on |
| 3 | The name counts with the same upper and lower case. Spaces around it and repeated ones do not matter | Exact: a phone that adds a space would refuse a correct name |
| 4 | Members get no email when their household is deleted | An email: a feature of its own, with a text and retries. The spec does not ask for one |

**One change in the high-level design**

Going online was postponed by the owner on 2026-12-31. The memory is measured and the runbook written.

| Where | Now | Proposed | Why |
|---|---|---|---|
| Section 13, phase 1, gate | "…; the app is online with test data only" | "…; the app runs in k3s on a developer's computer, and a runbook says how to put it online" | Otherwise phase 1 cannot end, and phase 2 does not need a server |
| Section 13, phase 3, scope | "Google login, …" | "Going online, Google login, …" | Its other parts need a server, at the latest |

After a yes, the spec's gate and step 4 say the same, and plan 015 notes that its task 8 waits.

---

### Task 1: The upload of the images

The first run of the workflow "Images" on `main` failed: GitHub refused the image of `agent`, after those of `backend` and `bff` had worked with the same rights. The package `homestock-agent` exists and is empty, so this looks like a fault while GitHub created it.

- [ ] **Step 1:** Repeat the failed run once: `gh run rerun <id> --failed`. Expected: all four images exist, for the commit b130db2.
- [ ] **Step 2:** If `agent` or `web` is refused again, find the cause before changing the workflow. If it cannot be found in the logs, the owner looks at the settings of the package, which this computer's sign-in may not read.

### Task 2: Deleting, from the contract to the database

Follow the `add-endpoint` and `add-migration` skills.

**Files**

- Contract: `contracts/openapi.yaml`
- `households`: `Action`, `Permissions`, `ManageHouseholds`, `HouseholdService`, `HouseholdStore`, `MembershipStore`, `InvitationStore`, their adapters, `HouseholdsController`; create `application/port/out/HouseholdContents.java`
- `inventory`: `ItemStore`, `ItemChangeStore`, `EntryStore`, `PlaceStore`, their adapters; create `application/service/HouseholdContentsService.java`
- Create `V9__find_entries_of_an_item.sql`
- Tests: `PermissionsTest`; create `DeleteHouseholdIntegrationTest` in `households`

**Produces**

```java
/** What other modules keep of a household. Every call needs a running transaction. */
@NamedInterface("contents")
public interface HouseholdContents {
  /** The household is locked. Waits for changes that are running, and leaves nothing behind. */
  void deleteAll(UUID householdId);
}

// ManageHouseholds
void delete(UUID userId, UUID householdId);

// Action
DELETE("deleting this household")
```

`DELETE /api/households/{householdId}`, `operationId: deleteHousehold`, answers 204, 401, 403 `not-allowed` or 404 `household-not-found`.

**The order, in one transaction:** lock the household → check the role → `HouseholdContents.deleteAll` → invitations → memberships → household. `deleteAll` locks every item of the household, in the order of their ids, before it deletes anything: changes → entries → items with their labels → places. A tap locks its item but not the household, so this makes the deletion wait for it, and a later tap finds no item.

`HouseholdService` takes a `List<HouseholdContents>`, so that a new module only has to implement the port.

- [ ] **Step 1: Write the failing tests.**

  `PermissionsTest`: `DELETE` is allowed for OWNER and refused for ADMIN, MEMBER and VIEWER.

  `DeleteHouseholdIntegrationTest`:

| Test | Proves |
|---|---|
| `only_an_owner_deletes` | 403 for the three other roles, 404 for a non-member with the same body as for an unknown id, 401 without a token. The household is still there |
| `nothing_is_left` | A household with members, a pending and an accepted invitation, places, items (one removed), every kind of change with an undo, and entries (open, ordered, done, text). Afterwards **every table of `core` with a column `household_id`**, found in `information_schema`, has no row of it, and `item_place` none of its items. A new table is covered by itself |
| `other_households_stay` | A second household of the same owner keeps every row |
| `it_never_existed` | Every member gets 404 for the household, its items and the list. A second `DELETE` gets 404. It is missing in `GET /api/households` |
| `its_invitation_is_not_valid` | The link answers `invitation-not-valid`, and a delivery that comes too late ends without an email or a retry |
| `a_tap_at_the_same_moment` | Another transaction holds an item with a `USED` change. The deletion waits, then succeeds, and nothing is left. With both requests at once, 20 times: the tap answers 201 or 404, the deletion 204 |
| `someone_joins_at_the_same_moment` | Accepting an invitation and deleting at once: 204, and the other gets 200 or `invitation-not-valid` |
| `a_large_household` | 1000 items with 20 changes and one done entry each: under 5 seconds |

- [ ] **Step 2:** `just test-java` → FAIL: `Action.DELETE` and the operation do not exist.
- [ ] **Step 3: Implement.** Without a full index on `shopping_list_entry (item_id)`, Postgres reads the whole table for each deleted item, so `V9` adds one. Run `a_large_household` without it first: if it makes no difference, leave the migration out and say so in the log of the plan. Log line: `Household {} deleted by user {}`.
- [ ] **Step 4:** `just lint-java test-java test-fast-tooling` → PASS. **Commit** `feat(backend): an owner can delete a household`

### Task 3: Deleting on the screen

**Files:** create `web/src/features/households/DeleteHousehold.tsx` and its test; modify `HouseholdSettings.tsx`, `householdCalls.ts`, `Home.tsx`, `shared/permissions.ts`, `shared/problems.ts`; `e2e/test_households.py`.

```text
Settings
  …
  Delete this household
  [Delete…]
     ↓
  This deletes "Apartment" for all 3 members, with its items, list and activity.
  It cannot be undone.
  Type the name of the household to confirm:
  [                    ]
  [Delete for good]  [Cancel]
```

**Produces:** `deleteHousehold(id): Promise<Result<void>>`, `mayDeleteHousehold(role): boolean`.

- [ ] **Step 1: Write the failing tests.**
  - Only an OWNER sees the section; ADMIN, MEMBER and VIEWER do not.
  - "Delete…" opens the question with the keyboard in the field. "Cancel" closes it and sends nothing.
  - Another name sends nothing, and the field says "This is not the name of the household." "apartment" is refused for "Apartment"; " Apartment " is accepted. A name with an emoji or two spaces inside can be typed as it is shown.
  - The right name sends one `DELETE`, also after a double click. Then the home page says "Apartment was deleted." and does not list it. The browser's back button does not bring back the old page.
  - 404 counts as deleted. An unreachable server shows `unreachable` and keeps what was typed. 403 shows "Your role does not allow this."
  - For Ben, on every tab: after a `household-not-found`, the page says "This household does not exist, or you are not a member of it."
- [ ] **Step 2:** `just test-web` → FAIL: there is no such button.
- [ ] **Step 3: Implement.** Everything of the household leaves the query cache.
- [ ] **Step 4:** End to end, at 360 px: Anna deletes a household that has Ben, items and an order. Both no longer see it, and Ben's open page says so. Prove that the test fails when the button sends nothing.
- [ ] **Step 5:** `just lint-web test-web test-e2e` → PASS. **Commit** `feat(web): delete a household`

### Task 4: Instructions and skills

Read `AGENTS.md`, `backend/AGENTS.md`, `web/AGENTS.md`, `docs/process.md` and the four skills against the code and against what went wrong in phase 1, as the local reports in `.superpowers/pr/` say.

- [ ] **Step 1:** For every sentence: is it true, and would a mistake follow without it? Correct what is wrong. Delete what a test already says by failing, or what nobody needed. **None of the files grows**, except by what tasks 2 and 3 add, such as how a `DELETE` is built and that a module with data of a household implements `HouseholdContents`.
- [ ] **Step 2:** Every path, command, test and class that they name exists. Check this with a script in the scratchpad, not a new check in the repository.
- [ ] **Step 3:** The outdated comment in `HouseholdAccess`, which calls itself the only published port.
- [ ] **Step 4:** `just lint test-fast` → PASS. **Commit** `docs: instructions that match the code after phase 1`. Its text says what prompted each change of a skill.

### Task 5: README, and the end of phase 1

- [ ] **Step 1:** README: the status (phase 1 complete, the agent is next, not online yet), "Try it" with a tenth step that deletes the household, and one picture of the "To buy" tab at phone size, made with test data. Follow "Try it" word by word on a fresh stack of its own, not on the owner's.
- [ ] **Step 2:** After the yes: the change in the high-level design, in a commit of its own, `docs: going online moves to phase 3`. Then the spec's gate and step 4, and the note in plan 015.
- [ ] **Step 3:** The gate of phase 1, point by point, each with the test that proves it.
- [ ] **Step 4:** `just lint test` and `just test-cluster` → PASS. **Commit** `docs: phase 1 is complete`

---

## Not in this step

- Going online: plan 015, task 8, when the owner wants it
- Restoring a deleted household, exporting data, deleting an account (phase 4)
- The small problems that earlier reviews left open, except the comment in `HouseholdAccess`. The one that may matter most: the page of an item that somebody else removed still looks alive after a reload
