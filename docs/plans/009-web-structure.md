# Web Structure by Feature Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The folders of the web app show its features, lint enforces how they may use each other, and nothing changes for a person.

**Architecture:** `app` puts the pages together, each folder in `features` holds one feature's components, API calls and tests, and `shared` holds what several features need. Imports go one way: `app` → `features` → `shared`. This is its own pull request, built after the backend structure ([008-backend-structure.md](008-backend-structure.md)) is merged and before step 5b ([007-step-5b-invitations.md](007-step-5b-invitations.md)), whose web paths change with it.

**Tech Stack:** as today. No new library: the rules use ESLint's own `no-restricted-imports` and `no-restricted-syntax`.

**Spec:** none for the folders. The behaviour to keep is [docs/specs/001-foundation.md](../specs/001-foundation.md) section 2.5, covered by the existing tests.

## Target structure

```text
web/src
├── main.tsx              stays: index.html names it
├── app                   App, Layout, styles.css
├── features
│   ├── households        Home, CreateHousehold, HouseholdForm, HouseholdPage, householdCalls.ts
│   ├── members           Members, memberCalls.ts
│   └── invitations       added in step 5b
├── shared                client.ts, result.ts, api.ts, permissions.ts, problems.ts
├── testing               testing.ts, test-setup.ts
└── generated             unchanged: from the contract, not committed
```

| Folder | May import, besides itself and libraries |
|---|---|
| `app` | `features`, `shared` |
| `features/households` | `features/members`, `features/invitations`, `shared` |
| any other feature | `shared` |
| `shared` | `generated` |
| test files | also `testing` |

`households` may use `members` and `invitations` because its page shows them as sections. They never import `households`. Types from `generated` may be used anywhere.

## Global Constraints

- Branch `phase-0/web-structure`, from `main` after pull request 008 is merged: both change `add-endpoint` and the 5b plan.
- No change in behaviour, text, styles or accessibility. No new dependency.
- Move files with `git mv`. Tests stay next to the file they test, and change only their imports. A test that needs another change is a finding, not something to adjust.
- All 58 web tests still run and pass.
- Relative imports, no path aliases and no `index.ts` files that only re-export.
- Folders inside a feature are not nested.
- The file with a feature's API calls ends in `Calls.ts`, such as `memberCalls.ts`. `members.ts` next to `Members.tsx` breaks on macOS, where file names ignore case.
- Every task ends green and is one commit. No `Co-Authored-By` line. A commit that changes a skill says what prompted it.

## Review Focus

1. **The test setup is not loaded** after its move: tests could then reach the network. `test-setup.test.ts` must run and pass. (Task 1)
2. **Styles missing in the built app:** component tests do not load `styles.css`, so they cannot notice. Compare the size of the built CSS. (Task 1)
3. **A role rule that changes while it moves:** `mayManage`, `assignableRoles` and `mayChangeDetails` are copied unchanged. (Task 1)
4. **Rules that match nothing:** each lint rule must be seen refusing a wrong import. (Task 1)

---

## Task 1: Move the files, with the rules that keep them there

**Files:**
- Move to `web/src/app/`: `App.tsx`, `Layout.tsx`, `styles.css`
- Move to `web/src/features/households/`: `Home.tsx`, `CreateHousehold.tsx`, `HouseholdForm.tsx`, `HouseholdPage.tsx`, `households.ts` (as `householdCalls.ts`)
- Move to `web/src/features/members/`: `Members.tsx`
- Move to `web/src/shared/`: `client.ts`, `api.ts`, `problems.ts`
- Move to `web/src/testing/`: `testing.ts`, `test-setup.ts`
- Move each `*.test.ts` and `*.test.tsx` with its file
- Create, with code cut from `households.ts`: `web/src/features/members/memberCalls.ts`, `web/src/shared/result.ts`, `web/src/shared/permissions.ts`
- Modify: `web/eslint.config.js`, `web/vite.config.ts` (`setupFiles: ["./src/testing/test-setup.ts"]`), `web/src/main.tsx`

**Interfaces** (all signatures as today):
- `shared/result.ts`: `type Result<T>`, `send<T>(request): Promise<Result<T>>`; the helper `result` stays private.
- `shared/permissions.ts`: `type Role`, `mayChangeDetails(role)`, `mayManage(actor, target)`, `assignableRoles(actor)`. It is shared because households, members and, in step 5b, invitations need it. It mirrors `Permissions` in the backend.
- `features/members/memberCalls.ts`: `type Member`, `listMembers`, `changeMemberRole`, `removeMember`.
- `features/households/householdCalls.ts` keeps `type Household`, `HouseholdSummary`, `NewHousehold`, `HouseholdChanges`, `listHouseholds`, `createHousehold`, `getHousehold`, `updateHousehold`. It does not re-export what moved.

- [ ] **Step 1: Write the lint rules first.** Add to `web/eslint.config.js`, after the existing block:

```js
/** Refuses imports whose path matches. A later block replaces an earlier one for the same file. */
function refuseImports(files, regex, message) {
  return {
    files: [files],
    rules: { "no-restricted-imports": ["error", { patterns: [{ regex, message }] }] },
  };
}

// In defineConfig(...):
{
  // A file anywhere else would escape the rules below.
  files: ["src/**/*.{ts,tsx}"],
  ignores: [
    "src/main.tsx",
    "src/app/*",
    "src/features/*/*",
    "src/shared/*",
    "src/testing/*",
  ],
  rules: {
    "no-restricted-syntax": [
      "error",
      { selector: "Program", message: "Put this file in app, a feature, shared or testing." },
    ],
  },
},
refuseImports(
  "src/shared/**/*.{ts,tsx}",
  "/(app|features)/",
  "shared must not use app or a feature.",
),
refuseImports(
  "src/features/**/*.{ts,tsx}",
  "/(app|features)/|^\\.\\./(?!\\.\\./)",
  "A feature uses only itself and shared.",
),
refuseImports(
  "src/features/households/**/*.{ts,tsx}",
  "/(app|features)/|^\\.\\./(?!\\.\\./|members/|invitations/)",
  "households uses only itself, members, invitations and shared.",
),
```

- [ ] **Step 2:** `just lint-web`. Expected: FAIL with "Put this file in app, a feature, shared or testing." for every file directly in `src` except `main.tsx`.
- [ ] **Step 3: Note the size of the built CSS** before the move: `pnpm --dir web build`, the `.css` line.
- [ ] **Step 4: Move the files,** split `households.ts` as above and correct the imports.
- [ ] **Step 5:** `just lint-web test-web`. Expected: PASS, with 58 tests, `test-setup.test.ts` among them. Then `pnpm --dir web build`. Expected: the CSS has the size from step 3.
- [ ] **Step 6: Prove Review Focus 4.** Add one wrong import at a time, run `pnpm --dir web exec eslint src`, see the matching message, and remove it: `shared/problems.ts` imports `../features/members/memberCalls`; `features/members/Members.tsx` imports `../households/householdCalls`, then `../../features/households/householdCalls`; `features/households/Home.tsx` imports `../../app/Layout`.
- [ ] **Step 7:** `just test-e2e`. Expected: PASS. Commit `refactor(web): sort the app into features`.

## Task 2: Write it down

**Files:**
- Modify: `web/AGENTS.md`, `.claude/skills/add-endpoint/SKILL.md`, `docs/plans/007-step-5b-invitations.md`

- [ ] **Step 1: `web/AGENTS.md`:** a section "Structure" with the folder tree, the import table and that lint enforces both. Also: a component, its API calls and its tests live together; something moves to `shared` only when a second feature needs it; production code never imports `testing`, which no rule checks. Correct the paths `src/client.ts`, `src/households.ts`, `src/styles.css` and `src/testing.ts`.
- [ ] **Step 2: The skill:** calls go in the feature's module, such as `web/src/features/members/memberCalls.ts`; role checks in `web/src/shared/permissions.ts`; correct the paths of `client.ts`, `testing.ts` and `problems.ts`.
- [ ] **Step 3: Task 6 of the 5b plan:** `Invitations.tsx`, `InvitationPage.tsx` and `invitationToken.ts` go to `web/src/features/invitations/`, and its calls to a new `invitationCalls.ts` there instead of `households.ts`. `HouseholdPage.tsx`, `App.tsx` and `styles.css` get their new paths.
- [ ] **Step 4:** search for old paths: `git grep -nE "src/(client|api|households|problems|testing|test-setup)\.ts|src/(App|Home|Layout|Members|HouseholdPage|HouseholdForm|CreateHousehold)\.tsx|src/styles\.css" -- . ':!docs/plans/00[1-6]*' ':!docs/plans/009*'`. Expected: only `tests/test_changed_projects.py`, which uses a path as an example. Run `just lint` and `just test-fast-tooling`. Expected: PASS. Commit `docs: describe the web structure`, with the skill change in its own commit.

Then: independent review of the whole branch, one fix pass, `prepare-pr`.

## Not in this plan

- Splitting `styles.css` per feature: at 191 lines, one file is easier to read.
- A library for server data such as TanStack Query, or loading pages on demand: neither is needed at this size.
- An ADR: the folders are cheap to change again, and `web/AGENTS.md` holds the rules.
