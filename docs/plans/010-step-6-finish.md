# Step 6: Finish Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The gate of phase 0 is met: a real browser proves that one person signs in, creates a household and invites a second one, who signs up and joins. A newcomer gets from cloning to a running app with the README alone.

**Architecture:** Playwright joins the existing pytest suite in `e2e/` and uses the same copy of the application. The HTTP tests stay as they are: they check tokens, status codes and timing, which a browser hides. Playwright covers only what a person sees. Two gaps in signing up through an invitation are closed first, because the gate runs through them.

**Tech Stack:** as before, plus `playwright` 1.66.1 (Python, synchronous API) with its headless Chromium.

**Spec:** [docs/specs/001-foundation.md](../specs/001-foundation.md): section 1 (gate), 2.1, 2.4, 3.6, 3.7, 3.9, 4 (end to end), step 6 of section 5. This plan changes two places in it, in Task 1 and Task 3.

## What a trial showed

Tried in a real browser with the end-to-end copy of the application, before writing this plan:

- A new person registers with an email address and a name, without a password. Keycloak asks for the password (twice, at least 12 characters) only after the address is confirmed.
- **Confirming in a new tab,** the usual case, ends on `/invitation` with "Open the link from your invitation email again". The token is in the session storage of the first tab only. With storage that all tabs share, the same steps ended on the invitation with "Accept", and accepting worked.
- **Confirming on another device** ends on Keycloak's page "Your account has been updated", with no way to Homestock. With a `baseUrl` on the client `homestock-bff`, the page shows "« Back to Application". The person then opens the invitation link again and signs in.

## Decisions to approve

| Decision | Why | Instead of |
|---|---|---|
| The token moves from session storage to local storage. It is forgotten after 1 day, after accepting, when it is not valid, and on signing out | Signing up works without going back to the first email. The token alone gives nobody access: accepting needs the invited, verified address | Keeping session storage and the extra step |
| Playwright in Python, next to the current tests | One copy of the application, one set of helpers for Keycloak and Mailpit | Playwright in TypeScript, which needs all of that a second time |
| The HTTP tests stay | They find the cause faster and do not break when a screen changes | Moving the whole suite, as plan 007 said |
| No skill or hook is removed | See Task 5 | |

## Global Constraints

- Branch `phase-0/step-6-finish`, from `main` after step 5b.
- No new feature. A problem found on the way is fixed only when it stops the gate or the README; others are reported.
- The token never appears in a URL that reaches a server, in logs, or in the address bar after the page has loaded.
- Browser tests find elements by role and visible name. They wait for something visible, never for a fixed time.
- Test accounts are made up (`…@example.com`) with the local password from `e2e/conftest.py`. No real address, no secret.
- A realm change reaches an existing local stack only after `just infra-reset`, which deletes its data. Never run it on the person's stack without asking.
- Write the test first and see it fail. Conventional Commits, no `Co-Authored-By` line. No file with instructions is longer than 200 lines.

## Review Focus

1. **An old invitation on a shared computer:** a token stored yesterday, or left by someone who signed out, is not shown to the next person. (Task 1)
2. **Two invitations at once:** accepting the first does not lose the token of the second, opened meanwhile in another tab. (Task 1)
3. **A browser that refuses storage** (blocked cookies and site data): the page still opens, and the token still leaves the address bar. (Task 1)
4. **Leaving while Accept is running:** a late answer does not pull the person to another page. (Task 2)
5. **A test that fails on a slow computer:** CI is slower than a laptop; no test depends on speed except the streaming check. (Tasks 3 and 4)

---

## Task 1: Signing up through an invitation

**Files:**
- Modify: `web/src/features/invitations/invitationToken.ts`, `InvitationPage.tsx`, `web/src/app/Layout.tsx`, `deploy/compose/keycloak/homestock-realm.json`, `docs/specs/001-foundation.md` (3.6), `web/AGENTS.md`
- Test: `web/src/features/invitations/invitationToken.test.ts`, `InvitationPage.test.tsx`, `web/src/app/App.test.tsx`, `deploy/tests/test_realm_file.py`

**Interfaces:**
- Produces: `takeTokenFromAddress(): void` and `storedToken(): string | null` as today, on local storage under the key `homestock.invitation`, as JSON `{token, until}` with `until` = now + 24 hours in milliseconds. `forgetToken(token?: string): void`: with an argument, only when that token is the stored one. When storage throws, the token is kept in a variable of the module, so the page works until it is reloaded.

- [ ] **Step 1: Write the tests.** `invitationToken.test.ts`: the existing four on local storage; `forgets a token after a day` (`vi.setSystemTime`; the entry is removed too); `ignores an entry it cannot read`; `forgets only the token it is given`; `works without storage` (`Storage.prototype.setItem` and `getItem` throw: `storedToken()` still returns it, and `location.hash` is empty). `InvitationPage.test.tsx`: `finds the invitation in another tab` (stored, no token in the address: the preview is shown); `accepting keeps the token of another invitation` (a second token is stored while Accept waits). `App.test.tsx`: `signing out forgets the invitation`. `test_realm_file.py`: `test_keycloak_pages_link_back_to_homestock` (`baseUrl == "${HOMESTOCK_URL}/"` on `homestock-bff`). Run `just test-web test-fast-stack`. Expected: FAIL.
- [ ] **Step 2: Implement.** `InvitationPage` calls `forgetToken(token)` with the token it used. `Layout`'s sign-out calls `forgetToken()` before it leaves the page.
- [ ] **Step 3: Spec 3.6,** last sentence: "The web app takes it out of the address and keeps it in the browser's local storage for up to a day, because confirming a new account often continues in another tab." Say the same in `web/AGENTS.md` in one line.
- [ ] **Step 4:** `just lint-web test-web lint-stack test-stack`. Expected: PASS. Commit `fix: keep an invitation while a new person confirms their address`.

## Task 2: Two small gaps from the review of step 5b

**Files:**
- Modify: `web/src/features/invitations/InvitationPage.tsx`, `Invitations.tsx`; tests next to them

- [ ] **Step 1: Write the tests.** `InvitationPage.test.tsx`: `a late answer does not leave another page` (click Accept, go to `/` through a link, release the answer: still on `/`; the token is forgotten); `focus returns to Accept after a failure` (offline); `focus goes to the heading when the invitation is not valid`. `Invitations.test.tsx`: `focus goes to the email field after sending` and `after a refused address`; `focus returns to Invite after another failure`; `focus stays where the person went meanwhile`. jsdom keeps the focus on a disabled button, so these tests blur it while the answer waits, as browsers do. Run `just test-web`. Expected: FAIL.
- [ ] **Step 2: Implement** with the pattern in `Members.tsx`: remember what gets the focus next, and set it after the render only when `document.activeElement` is `document.body`.
- [ ] **Step 3:** `just lint-web test-web`. Expected: PASS. Commit `fix(web): keep focus and place when an invitation answer is late`.

## Task 3: The gate, in a real browser

**Files:**
- Create: `e2e/screens.py` (steps a person takes), `e2e/test_gate.py`
- Modify: `e2e/conftest.py`, `justfile`, `.gitignore` (`e2e/.output/`), `.github/workflows/ci.yml` (job `e2e`), `docs/specs/001-foundation.md` (4, row "End to end")
- Test: `tests/test_workflows.py`

**Interfaces:**
- Produces, in `conftest.py`: fixture `chromium` (session, headless `Browser`); fixture `new_person` (function), a factory `() -> Page` where each call gets its own `BrowserContext` (viewport 360 × 740, `base_url=APP`, default timeout 15 seconds), closed after the test. When a test fails, each of its contexts saves a trace to `e2e/.output/<test name>-<n>.zip`. `Mailbox.link_for(address: str) -> str`: waits for the one email to this address, returns its link and removes the email, so a second one to the same address can be awaited.
- Produces, in `screens.py`: `sign_in(page: Page, email: str) -> None` (from a page with "Sign in", through Keycloak's form); `register(page: Page, email: str, first: str, last: str) -> None` (ends on "Email verification"); `choose_password(page: Page) -> None`; `create_household(page: Page, name: str) -> None`; `invite(page: Page, email: str, role: str) -> None`.
- Produces, in `justfile`: `playwright := "playwright==1.66.1"`, used by `test-e2e` and `test-fast-e2e` through `--with`, and a private recipe `browser` that `test-e2e` depends on: `uvx --from {{ playwright }} playwright install chromium --only-shell`, which does nothing when it is already there.

- [ ] **Step 1: Write `test_gate.py`**, marked `docker`.
  `test_second_person_signs_up_and_joins`: Anna signs in, creates a household with a random name, and invites `kim-<8 hex>@example.com` as MEMBER. A new person opens the link, and `page.url` is `{APP}/invitation`. They choose "Sign in", then "Register", and register. The link in Keycloak's email opens in a **new tab of the same context**; they choose a password. The page shows `Anna Adams invited you to "<name>" as MEMBER`; they click "Accept". The URL is `/households/<id>`, and the members list shows `Kim Kay (you)` as MEMBER. Anna reloads: she sees Kim as MEMBER and "No pending invitations.".
  `test_confirming_on_another_device`: as above, but the confirmation link opens in **another context** ("Click here to proceed", then the password). The link "« Back to Application" leads to `{APP}/`. There, the person opens the invitation link again, signs in with the new password and accepts.
- [ ] **Step 2: Run** `just test-e2e`. Expected: FAIL, because the fixtures do not exist. Then write them and the helpers. Expected: PASS.
- [ ] **Step 3: See the gate fail for the right reason.** Put session storage back in `invitationToken.ts`, run `test_gate.py`: `test_second_person_signs_up_and_joins` fails at the preview, and a trace exists in `e2e/.output/`. Restore the file; `git diff` is empty for `web/`.
- [ ] **Step 4: CI.** The job `e2e` uploads `e2e/.output/` with `actions/upload-artifact` (pinned by commit, as the others) only when it failed, for 7 days. `test_workflows.py`: `test_failed_browser_tests_leave_a_trace` checks the condition `failure()` and the path. The traces hold only made-up accounts of a stack that no longer exists.
- [ ] **Step 5: Spec 4,** the end-to-end row becomes two: "End to end, HTTP (pytest)": API through the BFF, sign-in, tokens, streaming, invitation email; "End to end, browser (Playwright)": the gate scenario; a VIEWER and a non-member; sign-out; leaving a stream by closing the tab.
- [ ] **Step 6:** `just lint-e2e test-e2e lint-tooling test-tooling`. Expected: PASS. Commit `test: a second person signs up and joins, in a real browser`.

## Task 4: The other browser checks of the spec

**Files:**
- Create: `e2e/test_screens.py`

**Interfaces:**
- Consumes: `new_person`, `screens.py` from Task 3; `Browser`, `new_household`, `signed_in` from the HTTP tests, to prepare data quickly.

- [ ] **Step 1: Write the tests.**
  `test_viewer_sees_no_controls`: Ben, a VIEWER, sees the name and members of the household, and no "Settings", "Remove", role select, "Pending invitations" or "Invite". A `PATCH` from his page (`page.evaluate` with `fetch` and the CSRF header) gives 403.
  `test_non_member_sees_not_found`: Ben opens the address of Anna's household and sees the same text as for an id that does not exist.
  `test_sign_out_ends_both_sessions`: Anna signs out and sees the landing page. "Sign in" shows Keycloak's password field again. The browser's "Back" shows no household.
  `test_closing_the_tab_ends_the_stream`: `page.evaluate` starts reading `/api/agent/stream-check?count=60` and resolves after the third event. The page closes, and `stack.logs("agent")` has `stream-check cancelled` within 5 seconds.
- [ ] **Step 2: Run** `just test-e2e`. These behaviours exist, so the tests should pass at once. Prove each one can fail: for the first, make Ben an ADMIN; for the second, a member; for the third, skip the click on "Sign out"; for the fourth, leave the page open. Each must fail; then undo it.
- [ ] **Step 3:** Run `just test-e2e` twice in a row. Expected: PASS both times. Commit `test: roles, sign-out and streaming in a real browser`.

## Task 5: Review of instructions, skills and hooks

What the work so far shows (transcripts and local reports):

| Item | Evidence | Proposal |
|---|---|---|
| Commit and push hooks | The commit hook stopped badly formatted instructions in the web restructuring | Keep |
| Format on edit | Runs on every edit of Python and web files | Keep |
| Protected files | Has never had to refuse an edit; CI has the same check for migrations | Keep: the mistake would break every database, and it costs nothing |
| `prepare-pr` | Used for every pull request | Keep |
| `write-adr` | Used for ADRs 1 to 6 | Keep |
| `add-endpoint` | Used in 5a and 5b; each use found gaps, now fixed | Keep |
| `add-migration` | Used once, one gap fixed | Keep, look again after the first migrations of phase 1 |
| `AGENTS.md`, folder table | `e2e/` and `contracts/` are missing | Add them |
| `backend/AGENTS.md`, "Rules" | One list is split in two by an empty line | Join it |

**Files:**
- Modify: `AGENTS.md`, `backend/AGENTS.md`
- Test: `tests/test_docs.py`

- [ ] **Step 1: Write the tests.** `test_folder_table_is_complete`: every folder in the root that git tracks is named in the table of `AGENTS.md`. `gradle/` and `.github/` join the "Repository tooling" row. `test_instructions_name_real_things`: every path in backticks that starts with a tracked root folder, and every `just <recipe>`, in `AGENTS.md`, `*/AGENTS.md` and `.claude/skills/*/SKILL.md` exists; paths with `<`, `…` or `*` are skipped. Run `just test-fast-tooling`. Expected: FAIL for `e2e/`, `contracts/`, `gradle/` and `.github/`.
- [ ] **Step 2: Correct** what the tests find, and the two rows above. Then read each file once as a newcomer, and remove what the code, a test or another file already says.
- [ ] **Step 3:** `just lint-tooling test-tooling`. Expected: PASS. Commit `docs: check that instructions name what exists`.

## Task 6: README, tried from a fresh clone

**Files:**
- Modify: `README.md`

- [ ] **Step 1: Correct the text.** Status: phase 0 is complete; people can sign up, create households, invite others by email and manage roles; places, items and stock come in phase 1. Add "Try it": five short steps from signing in as Anna to Ben accepting an invitation from Mailpit. Add `just e2e`, which downloads a headless browser of about 100 MB on its first run.
- [ ] **Step 2: Follow it literally** in a fresh clone of the branch in a temporary folder, next to the person's own stack: `COMPOSE_PROJECT_NAME=homestock-readme` and the other ports of `e2e/conftest.py`. Run `just setup`, `just up`, "Try it" by hand in the browser at 360 px wide, `just down`. Note every step the README does not mention, and correct it. Then remove that project's containers and volume and the folder.
- [ ] **Step 3:** `just lint test`. Expected: PASS. Commit `docs: finish the README for phase 0`.

Then: independent review of the whole branch, one fix pass, `prepare-pr`. The gate also needs a green CI, so the step is done when the pull request passes.

## Not in this step

- Growing pauses between email retries, a limit on repeated invitations, and a mail server with login and encryption: before the first deployment that sends real emails (phase 1).
- Keycloak pages in Homestock's own design.
- Browser tests in Firefox and Safari.
- Moving the slow HTTP tests to run side by side. The two-minute stream is half of the suite's four minutes.
