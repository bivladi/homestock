---
name: write-adr
description: Use when a decision with lasting impact was made or changed, such as a technology, a boundary between services, a data format or a security rule, or when someone asks for an ADR
---

# Write an ADR

An ADR lets someone who joins in a year understand why, and judge whether the reason still holds.

## Before writing

Find the real decision and its reasons in the spec, the plan, the pull request or the conversation. If the reason or the rejected options are not recorded anywhere, ask. Never invent them.

## File

`docs/adr/NNNN-short-title.md`. `NNNN` is the highest existing number plus one, with four digits. Numbers are never reused.

```markdown
# N. The decision as a short statement

Status: accepted · YYYY-MM-DD

## Context

The situation and the forces that matter, without naming the choice yet.

## Decision

What we do, in the present tense.

## Alternatives considered

- **Option**: what speaks for it, and why it was rejected.

## Consequences

- What becomes easier.
- What becomes harder or what we give up.
- When to look at this decision again.
```

`Status` is `proposed`, `accepted` or `superseded by NNNN`.

## Rules

- At least two alternatives that someone could seriously have chosen, each with its strongest argument. Doing nothing counts when it was possible.
- At least one negative consequence. A decision without a cost was not a decision.
- Fits on one page. Details belong in the spec; link to it.
- An accepted ADR is not rewritten. A new decision gets a new ADR, and the old one becomes `superseded by NNNN`.

Check the result with `just test-fast-tooling`.
