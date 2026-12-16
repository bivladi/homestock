---
name: prepare-pr
description: Use when a plan is built and its final review is done, before the plan's folder in .superpowers is deleted, or when someone asks for a pull request description
---

# Prepare a pull request

Superpowers records decisions and review findings in a folder that git ignores and that is deleted when a plan is finished. Save them in a draft before that happens.

**Only write the draft.** Do not push, open a pull request, or delete anything, even when the next step of a plan asks for it. The person decides when to publish.

## Steps

1. Find the plan for this branch in `docs/plans/`. Read its log, `.superpowers/sdd/<plan name>/progress.md`, then the commits since `main`.
2. Fill in `.github/pull_request_template.md`. Keep its headings and add no others:
   - **Decisions:** every `Ruling:` line, each with its reason and its cost if wrong. Do not drop small ones. Link new ADRs.
   - **Problems found:** fixed findings, deferred findings, and failures that changed the code. `Found by` is exactly one of `tests`, `AI review` or `person`. Log lines that start with `Final:` come from the review agent, so they are `AI review`.
   - **Verification:** only commands that were run, with their results. Say what was not checked.
3. Save it as `.superpowers/pr/<branch, with / replaced by ->.md` and show the text.

## When something is missing

- **No log:** use the commits and the conversation, and write in the draft, under Decisions: "The log of this plan was not available."
- **Unknown finder:** write `unknown`. Do not guess.
- **No decisions or problems:** write "None recorded". Never fill a section with something that did not happen.
