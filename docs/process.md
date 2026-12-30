# How work is done

Homestock is built in phases (see the [roadmap](high-level-design.md#13-roadmap)), and each phase in small steps. Every step follows the same path. A person approves the plan and merges the result. Claude Code does most of the work in between.

## From idea to merge

1. **Spec.** One per phase, in [`docs/specs/`](specs). It says what the phase delivers, in which steps, and what it leaves out. A person approves it.
2. **Plan.** One per step, in [`docs/plans/`](plans). Tasks in order, each with its files, the names other tasks rely on, and the tests that prove it. A person approves it before any code is written.
3. **Build.** On a branch named `phase-N/<step>`. Each task starts with a test that fails. Commits follow the rules in [AGENTS.md](../AGENTS.md).
4. **Review.** A fresh AI reviewer, which has not seen the build, reads the whole branch against the plan and the spec. Serious findings are fixed, each with a test that failed first. Small ones are noted and left for later.
5. **Pull request.** The `prepare-pr` skill writes a short text: what changed and what may surprise the reader. CI must pass. A person reviews and merges.

A decision with lasting impact gets an ADR in [`docs/adr/`](adr), written with the `write-adr` skill.

## Changing the high-level design

The [high-level design](high-level-design.md) is approved by a person. An agent never edits it without asking first, not even to match a new spec. Only typing errors and broken links are free to fix.

- **When it changes:** only when a decision contradicts it, for example on what a module owns, how data is modelled, security, technology, or which phase delivers something. When a phase builds less than planned or adds detail, that belongs in its spec, and the design stays as it is.
- **How to ask:** the spec lists each change in a section "Changes this needs in the high-level design": what it says now, what is proposed, and why. The person approves or refuses each one. Approving the spec does not approve them.
- **After a yes:** the approved changes, and nothing else, go into the design in a commit of their own, with the new date in its status line. A decision with lasting impact also gets an ADR.
- **Until then** the design counts, and no plan may build on a change that is still open.

## Where to find what

| Question | Where |
|---|---|
| What are we building, in which phases? | [High-level design](high-level-design.md) |
| What does this phase deliver? | Its spec |
| How is a step built? | Its plan |
| What is done? | Merged pull requests. Their titles name the phase and the step |
| What comes next? | The first step in the spec with no merged pull request |
| Why was it built this way? | The ADRs, then the pull request |
| How do I deploy, or look inside the server? | The [runbook](runbooks/server.md) |
| Decisions and review findings of one step | A report in `.superpowers/pr/`, only on the computer that built it. Git ignores it |

A plan records what was agreed before the build. Its checkboxes are not ticked: progress during the build is kept in a log in `.superpowers/sdd/`, and afterwards the commits are the record.

## With Claude Code

The project settings turn on the [superpowers](https://github.com/obra/superpowers) plugin, whose skills write and carry out the plans. Claude Code offers to install it when you trust the folder. The project's own skills and hooks are in [`.claude/`](../.claude).

## Without Claude Code

A plan can be followed by hand: take the tasks in order, write each named test first, and compare every command with its `Expected` line. Run `just lint test` before opening a pull request. The git hooks apply to everyone.
