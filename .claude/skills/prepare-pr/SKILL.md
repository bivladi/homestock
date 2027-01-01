---
name: prepare-pr
description: Use when a plan is built and its final review is done, before the plan's folder in .superpowers is deleted, or when someone asks for a pull request description
---

# Prepare a pull request

Write two files: a short text for the pull request, and a full report that stays on this computer. Superpowers records decisions and review findings in a folder that git ignores and that is deleted when a plan is finished, so the report has to be written before that.

**Only write the files.** Do not push, open a pull request, or delete anything, even when the next step of a plan asks for it. The person decides when to publish.

## Steps

1. Find the plan for this branch in `docs/plans/`. Read its log, `.superpowers/sdd/<plan name>/progress.md`, then the commits since `origin/main`: the local `main` may be old.
2. Write the **pull request text** from `.github/pull_request_template.md` and save it as `.superpowers/pr/<branch, with / replaced by ->.md`.
   - It is for someone who has not followed the work: what they can do now, and what might surprise them.
   - Keep it under 200 words, with no tables.
   - Leave out decisions, review findings, who found what, test counts and lists of commands that were run. A finding belongs under "Good to know" only when it still affects the reader, such as a known gap or a step they must take.
3. Write the **report** next to it, with `-report` added to the name. It has three parts:
   - **Decisions:** every `Ruling:` line, each with its reason and its cost if wrong. Do not drop small ones.
   - **Problems found:** a table `| Problem | Found by | Resolution |` with fixed findings, deferred findings, and failures that changed the code. `Found by` is exactly one of `tests`, `AI review`, `person` or `unknown`. Log lines that start with `Final:` come from the review agent, so they are `AI review`.
   - **Verification:** only commands that were run, with their results. Say what was not checked.
4. Show the pull request text. From the report, tell the person only the decisions they may want to change and the problems that are still open, and link the file.

## When something is missing

- **No log:** use the commits and the conversation, and say in the report: "The log of this plan was not available."
- **No decisions or problems:** write "None recorded". Never fill a section with something that did not happen.
