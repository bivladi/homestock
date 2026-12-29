# 7. Keep an amount and a record of every change

Status: accepted · 2026-12-29

## Context

The members of a household tap when they use something, often at the same moment, and correct the amount when it is wrong. They want to see who did what and to take a mistake back, also when others have changed the amount since. Later the AI agent will need to know how fast things are used. Showing the list of items, up to 1000, must stay fast.

## Decision

An item holds its current amount. Every change of it also adds a row to `item_change`: who, when, what kind, the difference and the amount after it. Rows are only added, never edited or removed. An undo is one more row, which reverses the difference of an earlier one.

- Both are written in one transaction that locks the item first. A change of anything else about the item locks the household before that.
- The amount is always the sum of the differences. Starting to count is a change from 0, stopping is a change to 0.
- The version of an item does not cover the amount, so a tap does not make somebody's open form outdated.

The rules are in [section 2.3 of the spec](../specs/002-core-domain.md#23-changing-the-amount).

## Alternatives considered

- **Only an amount on the item**: the least work, and nothing can disagree. Rejected because nobody could tell who used the last one, and the activity and undo would need a record anyway.
- **Only the changes, and the amount computed from them**: one source of truth. Rejected because every list would add up all changes of all items, and refusing to use more than there is would need a lock on the item all the same.
- **An amount for each item and place**: it could also say where things are. Rejected because every screen and rule would carry a detail that nobody uses yet. It can be added later: a change would also name its place.
- **Entity history with Hibernate Envers**: nothing to write ourselves. Rejected because it keeps old values, not what a person did, so an undo or "used 1" would have to be guessed from them.

## Consequences

- Activity and undo come from the same rows, and so can later numbers about how fast things are used.
- Two people who tap at once both count, and wait for each other only when they use the same item.
- The amount and its changes can disagree if code changes one without the other. Only the services of `inventory` write them, and a test compares the two, but the database does not check it.
- Every way to change an item must lock it before reading it. Forgetting that brings back an old amount.
- The table grows with every tap and is never cleaned up.
- Look at this again when a household wants amounts per place, or when the table slows down the activity.
