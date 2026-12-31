# Phase 1: core domain

Status: approved · 2026-12-29, changed 2026-12-31: going online moved to phase 3
Parent: [high-level design](../high-level-design.md)

## 1. What this phase delivers

A household no longer runs out of things. People tap when they use something, the app notices what is low, and one shared "to buy" list shows what to get and what is already on its way.

**Why:** things ran out at home. The members of a household are willing to tap "used one", but not to type grams or dates. They shop in different shops and mostly online, where a day or more passes between ordering and having.

**Gate:** in the automated end-to-end test, Anna adds an item with a minimum, Ben uses it until it is low, it appears under "To buy", Anna orders it, Ben sees that it is on its way, and after "Arrived" the amount is right and the activity shows who did what. The app runs in k3s on a developer's computer, and a [runbook](../runbooks/server.md) says how to put it online.

### Goals

- Using something takes one tap, on a phone.
- Nobody has to notice that something is low, and nobody orders it twice.
- The amount in the app is what is at home, not what has been ordered.

### Not in this phase

- Expiry dates, prices, spending and waste charts, barcodes and product details. They stay planned for a later phase.
- Amounts per place. Places are labels; see 3.2 for how amounts could be added.
- Grams, litres and converting between units
- Several lists, shops, and what to buy where
- Reminders by email or push
- Events sent to Python: they come with their first reader, the agent (Phase 2)
- Going online, real household data, backups, automatic deployment (Phase 3)

It would be a failure if keeping the app right became a chore. When in doubt, a feature asks for less typing.

## 2. Behaviour

### 2.1 Items

- An item is something the household keeps, such as "Toilet paper". Its name has 1 to 80 characters and is unique in the household, without regard to upper and lower case.
- It has one amount for the whole household, in whole things from 0 to 9999, and an optional word for them, such as "rolls" (up to 20 characters).
- It has a minimum from 0 to 9999, preset to 2: with one left, there is still time to buy.
- An item can be **not counted**, such as olive oil. It then has no amount, and its minimum is kept but not used.
- An item is **low** when its amount is below its minimum, or when somebody marked it "running low". A minimum of 0 means "never remind me".
- Removing an item takes it off every list, after a confirmation. Its entry under "To buy" or "On its way" goes too, which the confirmation says. Its past activity stays, and its name can be used again.
- A household can have 1000 items.

### 2.2 Places

- A place is a label, such as "Bathroom". An item has none, one or several. Moving something means changing its labels.
- Each household has its own list of up to 50 places. People pick from it, or add a new place while editing an item. Names follow the same rules as item names.
- Renaming a place changes it on every item. Removing one takes the label off its items and leaves the items alone; the confirmation says how many there are.
- The list of items can be filtered by place, by "low", and by typing part of a name.

### 2.3 Changing the amount

| Action | Effect |
|---|---|
| Used one `[-]` | One less. Refused when nothing is left |
| Correct | Sets the amount that is really there. Also starts or stops counting |
| Running low | Marks the item as low, counted or not. The mark can be taken away again |
| Bought, Arrived | More, see 2.4. Also removes the "running low" mark |

- Two people who tap at the same moment both count.
- Sending the same tap twice, for example after a lost connection, counts once.
- **Undo** is offered right after a change and in the activity. It reverses a change of the amount or of the "running low" mark, whoever made it. Adding and removing an item cannot be undone. A change can be undone once, and an undo cannot be undone. It is refused if the amount would fall below 0 or rise above 9999, if the item is no longer counted or is counted again, if the mark was already changed back, or if the item was removed. Undoing "Arrived" or "Bought" does not depend on the mark: it comes back, or stays if somebody has set it again.

### 2.4 To buy

One list per household, in two parts:

```text
To buy
  Dish soap        1 left, minimum 2          [Ordered] [Bought]
  Olive oil        running low                [Ordered] [Bought]
  Birthday candles added by Ben               [Ordered] [Bought]  [x]
On its way                                    [Everything arrived]
  Toilet paper     8, ordered by Anna, yesterday   [Arrived] [Put back]
```

- Low items appear by themselves, and disappear when they are no longer low.
- People can add an item that is not low, or an entry of free text (1 to 80 characters) for something the household does not track. An entry can be removed with `[x]`, unless its item is low.
- **Ordered** moves an entry to "On its way", for everyone. It stays there even if the item is no longer low.
- **Arrived** and **Bought** raise the amount and finish the entry.
- For counted items the app asks how many when ordering or buying, and suggests what is missing up to the minimum, but at least 1. For anything else it asks nothing. "Arrived" suggests the number that was ordered. Both can be changed. When fewer arrive, the order is finished anyway, and the item appears again if it is still low.
- **Everything arrived** takes every order as it was ordered. If one fails, it stays on its way and the others still count.
- **Put back** is for an order that will not come. The entry returns to "To buy". If the item is no longer low, it counts as added by the person who put it back, so it stays until somebody removes it.
- A list can have 200 entries added by people.
- An item is on the list once: either "To buy" or "On its way".
- If two people tap "Ordered" for the same entry, the second is told who ordered it already.
- An item that arrives and is still low appears under "To buy" again.
- Undoing "Arrived" puts the order back on its way. Undoing "Bought" brings back an entry that a person had added. If the item is on the list again by then because a person added or ordered it, only the amount changes. An entry that the app has added since gives way.
- Entries of free text do not become items and do not appear in the activity.

### 2.5 Activity

What happened to the items of a household, newest first: added, used, corrected, bought, arrived, marked as running low, undone and removed. Each change shows who, when, which item, and the change, such as "Anna used 1 Toilet paper, 7 left". Someone who has left the household is still named.

Changes to members and settings are logged, as in Phase 0, and do not appear here.

### 2.6 Roles and permissions

These rows are added to the [table of Phase 0](001-foundation.md#23-roles-and-permissions):

| Action | VIEWER | MEMBER | ADMIN | OWNER |
|---|---|---|---|---|
| See items, places, the list and the activity | ✓ | ✓ | ✓ | ✓ |
| Add, change and remove items and places | | ✓ | ✓ | ✓ |
| Change amounts, undo, use the list | | ✓ | ✓ | ✓ |
| Delete the household | | | | ✓ |

### 2.7 Deleting a household

An OWNER can delete a household after typing its name. Everything in it is deleted for good, for all members, including open invitations. Afterwards it answers like a household that never existed.

### 2.8 Confirming an email address

Keycloak's link to confirm a new address is valid for 24 hours instead of 5 minutes. Other links from Keycloak, such as a password reset, keep their short life.

### 2.9 Screens

Opening a household shows "To buy" first. The members and settings of Phase 0 move to their own tab.

```text
Apartment                                Item
┌──────────────────────────────────┐     ┌──────────────────────────────┐
│ ← Apartment             Anna ▾   │     │ ← Toilet paper               │
│ To buy 3 | Items | Activity | ⚙  │     │  7 rolls     [-]  [Correct]  │
│ [Search…        ] [Place ▾] [+]  │     │  Minimum 4                   │
│  Toilet paper    7 rolls    [-]  │     │  Places  Bathroom, Storage   │
│   Bathroom, Storage              │     │  [Running low]               │
│  Dish soap       1 bottle   [-]  │     │  [Add to list]  [Edit]       │
│   Kitchen · low                  │     │  [Remove]                    │
└──────────────────────────────────┘     └──────────────────────────────┘
```

- The home page shows next to each household how many things it has to buy.
- A screen is up to date when it is opened, when the browser tab comes back to the front, and after each own change. There is no live update.
- Everything works from 360 px wide. Controls a user may not use are hidden, and the server still checks every action.

## 3. Technical design

### 3.1 Approaches for the amount

| Approach | For | Against |
|---|---|---|
| Only a number on the item | Least work | Nobody can tell who used the last one; activity and undo need something separate |
| **A number and a record of every change** (chosen) | Activity and undo come from the same record; the agent can later see how fast things are used | One more table, which must always agree with the number |
| An amount for each item and place | Amounts per place from the start | Every screen and rule carries a detail that nobody uses |

### 3.2 Database

New tables in `core`:

| Table | Columns |
|---|---|
| `item` | id, household id, name, unit word, amount (null: not counted), minimum, marked low, version, created at, removed at |
| `place` | id, household id, name, version, idempotency key, created at |
| `item_place` | item id, place id |
| `item_change` | id, item id, household id, kind, by, at, amount difference, amount after, counting started or stopped, mark set or removed, idempotency key, undoes, entry id |
| `shopping_list_entry` | id, household id, item id or text, status (TO_BUY, ORDERED, DONE), quantity, added by (null: by the app), ordered by, ordered at, version |

- The number and its change are written in one transaction that locks the item first. The database itself refuses a negative amount. Starting to count is a change from 0, and stopping is a change to 0, so the amount is always the sum of the changes.
- When an item becomes low, its entry is added in the same transaction, unless it has an open one. When it is no longer low, an entry that the app added and nobody ordered is removed. A unique index allows one open entry for each item. The migration of step 3 adds entries for items that are low by then.
- The version of an item covers its name, unit word, minimum, places and the "running low" mark. A tap on `[-]` does not make somebody else's edit outdated.
- In Phase 2 the agent's approval id becomes the idempotency key of its changes.
- **Amounts per place, later:** a change would also name a place, and a new table would hold the amount for each item and place. The total stays where it is.

### 3.3 Code structure

- One new module, `inventory`, holds items, places, changes and the list, because "Arrived" changes an entry and an amount in one transaction.
- `households` publishes an input port that answers what a user may do in a household. The rules stay in its `Permissions`, which gets the new rows.
- Deleting a household removes the data of `inventory` in the same transaction, without `households` depending on `inventory`.

### 3.4 API

Paths name things, never actions. The method says what happens to the thing:

- `POST` to a collection adds to it and answers 201 with the address of the new thing. `GET` only reads. `PATCH` sets fields to the values it sends. `DELETE` removes.
- Something that happened, such as using one, is a thing of its own: a **change**. It is added, never edited or removed, so an undo is one more change.
- A state, such as "running low" or "ordered", is a field.

All paths start with `/api/households/{householdId}`.

| Path | Methods | Notes |
|---|---|---|
| (the household itself) | `DELETE` | New; the rest exists since Phase 0 |
| `/places` | `GET`, `POST` | |
| `/places/{placeId}` | `PATCH`, `DELETE` | |
| `/items` | `GET`, `POST` | `POST` takes the first amount |
| `/items/{itemId}` | `GET`, `PATCH`, `DELETE` | `PATCH` sets any of name, unit, minimum, places, amount and running low |
| `/changes` | `GET`, `POST` | `GET` is the activity: newest first, 50 at a time, `?itemId=` for one item |
| `/changes/{changeId}` | `GET` | |
| `/shopping-list/entries` | `GET`, `POST` | `GET` returns open entries; `?status=ORDERED` for one part. `POST` takes an item or a text |
| `/shopping-list/entries/{entryId}` | `GET`, `PATCH`, `DELETE` | `PATCH` sets status and quantity. `DELETE` refuses an order and an entry whose item is low |

What a tap sends:

| Tap | Request |
|---|---|
| Used one | `POST /changes` `{"type": "USED", "itemId": "…", "quantity": 1}` |
| Undo | `POST /changes` `{"type": "UNDO", "changeId": "…"}` |
| Correct | `PATCH /items/{itemId}` `{"version": 3, "amount": 5}`; `"counted": false` in place of an amount stops counting |
| Running low, and back | `PATCH /items/{itemId}` `{"version": 3, "runningLow": true}`, or `false` |
| Add to the list | `POST /shopping-list/entries` `{"itemId": "…"}` or `{"text": "Birthday candles"}` |
| Ordered | `PATCH /shopping-list/entries/{entryId}` `{"version": 1, "status": "ORDERED", "quantity": 8}` |
| Arrived, Bought | `PATCH /shopping-list/entries/{entryId}` `{"version": 2, "status": "DONE", "quantity": 8}` |
| Put back | `PATCH /shopping-list/entries/{entryId}` `{"version": 2, "status": "TO_BUY"}` |

- **Used one is not a `PATCH` of the amount.** "Now 7" from two people at once would lose a tap; "one less" twice does not.
- A `PATCH` that corrects an amount, marks an item or finishes an entry also writes the change that the activity shows. Clients can add only `USED` and `UNDO` themselves.
- Every `PATCH` carries the version it is based on, as for households. An outdated one returns 409 `version-conflict`, so an order cannot arrive twice.
- `POST` carries an `Idempotency-Key` header, a random id for each tap. The same key again answers with the first result and changes nothing.
- "Everything arrived" sends one `PATCH` for each order.
- `GET /api/households` also returns how many things there are to buy.
- Breaking a rule returns 409 with a stable code, such as `none-left`, `already-undone` or `name-taken`. Errors keep the format of Phase 0.

Step 1 adds these conventions to the `add-endpoint` skill, so later endpoints follow them.

### 3.5 First deployment

**First a test on a developer's computer**, before anything is paid for: k3s in Docker (k3d), limited to the memory of the planned server, runs the application together with what Phase 3 adds (Argo CD, Grafana with logs and traces). Memory is measured idle and during the gate scenario. If it does not fit, the server or the plan for Phase 3 changes first.

On 2026-12-29 the application of Phase 0 used about 1.6 GB idle and 1.9 GB under light load, in Docker on an ARM Mac without memory limits. Keycloak took the most, about 0.7 GB.

**Then the server**, in phase 3 or whenever the owner wants it:

- The whole application runs on one VM, at its own address, with HTTPS.
- **Test data only.** Nobody can register, and only test accounts exist, with passwords that are not in the repository. Emails stay in Mailpit, which is not open to the internet. All data may be deleted at any time.
- `main` builds the images. A person starts each deployment.
- Memory is measured again there, because the processor and the limits differ.
- How it runs (provider, k3s from the start or Docker Compose first) is decided in the plan of that step. It costs money and needs accounts, so the owner sets those up.

## 4. Tests

| Level | Covers |
|---|---|
| Java unit | When an item is low, suggested quantities, what undo does to each kind of change, every new cell of the permission table |
| Java integration (Testcontainers) | Two people using the last one at once; two people ordering the same item; a repeated idempotency key; an item that becomes low gets exactly one entry; the amount always equals the sum of its changes; deleting a household leaves nothing behind |
| Web unit | One tap uses one, undo, suggestions, controls hidden by role |
| End to end, browser | The gate scenario at 360 px; a VIEWER sees everything and changes nothing |
| Deployment | The gate scenario against k3s on this computer, and later the server; registration is refused; Mailpit is not reachable |

## 5. Steps

Each step ends in a working state and is reviewed before the next begins.

| Step | Delivers | Done when |
|---|---|---|
| 1. Items and places | Module `inventory`, items with a first amount, places, search and filter, household tabs | A member adds and finds items; a viewer only sees them |
| 2. Amounts | Used, correct, running low, activity, undo; ADR 7 on the amount and its changes | The amount equals its changes, also when people tap at once |
| 3. To buy | The list, ordered, arrived, bought, numbers on the home page | The gate scenario passes locally |
| 4. First deployment | A local test at the size of the server, the chart and the runbook for it; Keycloak's link valid for 24 hours | Memory use is known before a server is ordered; the gate scenario passes in k3s, with HTTPS |
| 5. Finish | Deleting a household, README, review of instructions and skills | The gate is met |

## 6. Decisions confirmed at approval

| Question | Decision |
|---|---|
| Which minimum does a new item get? | 2, so the reminder comes when one is left |
| Who may undo? | Every member except a VIEWER, also changes made by others |
| Is a household deleted for good? | Yes, at once, after typing its name |
| How long is the link to confirm an address valid? | 24 hours |
| When does the first deployment come? | In step 4, after the list. Memory is tested locally first |

## 7. Changes in the high-level design

All six were approved on 2026-12-29 and are in the high-level design (see [process](../process.md#changing-the-high-level-design)).

| # | Before | Now | Why |
|---|---|---|---|
| 1 | Stock is an amount for each item and location; a location has a type | One amount for each item; places are labels | Entering a room for every use is work that nobody needs yet |
| 2 | Shopping lists that are DRAFT, ACTIVE or DONE | One "to buy" list with orders on their way | One list is enough, and orders must not be made twice |
| 3 | `Quantity` converts between g and kg, ml and l | Whole things in Phase 1, `Quantity` later | People will tap, not measure |
| 4 | Phase 1 has expiry dates, spending, Open Food Facts and events | Events move to Phase 2, the others to a later phase | They do not help a household to avoid running out |
| 5 | Modules `shopping`, `insights` and `audit` | They stay planned. In Phase 1, `inventory` holds the list and the record of changes | "Arrived" changes an entry and an amount together |
| 6 | Entity history with Hibernate Envers | Our own record of each change | Activity and undo need who, what and why, not only old values |
