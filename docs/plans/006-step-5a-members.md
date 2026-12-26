# Step 5a: Members and Roles Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A member sees who belongs to a household and with which role; an ADMIN or OWNER changes roles and removes members within their rights; anyone can leave, and a household never loses its last OWNER.

**Architecture:** The permission table of spec 2.3 becomes complete domain code in `Permissions`, including the invitation rows that step 5b uses. Three operations are added to the contract with the `add-endpoint` skill: list members, change a member's role, remove a member (removing yourself is leaving). Every membership change first locks the household row (`select … for update`), then reads the caller's and the target's roles, so two OWNERs acting at once cannot leave the household without one. The household page gets a members section. This is the first of two pull requests for step 5; invitations and emails follow in [007-step-5b-invitations.md](007-step-5b-invitations.md).

**Tech Stack:** as in step 4: contract-first OpenAPI, Spring JDBC (`JdbcClient`), Spring Modulith and ArchUnit, React with openapi-fetch.

**Spec:** [docs/specs/001-foundation.md](../specs/001-foundation.md): sections 2.3, 2.5 (household screen: members, leave), 3.2 (lock rule), 3.5 (members rows), 3.8, 4 and step 5 of section 5.

## Global Constraints

- Branch `phase-0/step-5a-members`, from `main` after step 4 was merged (e21a158).
- The permission table of spec 2.3, every cell, exactly as written. An ADMIN can assign only MEMBER and VIEWER. A household always keeps at least one OWNER: the last OWNER cannot leave, be removed or be given a lower role.
- A person who is not a member gets 404 for that household; a member without the right role gets 403. Breaking a household rule, such as removing the last OWNER, returns 409.
- Every membership change locks the household row first.
- Errors are Problem Details with a stable `code`. Logs carry ids, roles and field names only: no names or emails.
- The layout works from 360 px wide. Controls a user may not use are hidden; the server still checks every action.
- Write the test first and see it fail. Conventional Commits, no `Co-Authored-By` line. A commit that adds or changes a skill or hook says what prompted it.

## Review Focus

1. **Two OWNERs acting at once:** both leave, or each removes the other, at the same moment. Exactly one succeeds and the household keeps an OWNER. (Task 2)
2. **An ADMIN reaching above their role** with a crafted request: promoting someone, or themselves, to ADMIN or OWNER, or changing or removing an ADMIN or OWNER. 403 and nothing changes. (Tasks 1 and 2)
3. **The last OWNER demoting themselves** to ADMIN through the role select, not through "Leave": 409 `last-owner`, the role stays. (Task 2)
4. **A role value the server does not know** (`"owner"`, `"GUEST"`, missing): 400 `invalid-request`, nothing changes. (Task 2)
5. **A person who just left or was removed** keeps the page open and clicks again: 404, and the page says the household is gone for them rather than "Something went wrong". (Task 3)

---

## Task 1: The whole permission table, and the boundary checks

**Files:**
- Modify: `households/domain/Action.java`, `Permissions.java`, `NotAllowedException.java`; `backend/src/test/java/dev/homestock/households/domain/PermissionsTest.java`; `backend/src/test/java/dev/homestock/ArchitectureTest.java`
- Create: `households/domain/LastOwnerException.java`, `households/domain/Owners.java`, test `OwnersTest.java`

**Interfaces:**
- Produces: `enum Action { VIEW, LEAVE, CHANGE_DETAILS, MANAGE_INVITATIONS }`; `Permissions.allows(Role, Action)`; `Permissions.mayAssign(Role actor, Role role)` (give this role, by invitation or role change: OWNER any, ADMIN only MEMBER and VIEWER, others none); `Permissions.mayManage(Role actor, Role target)` (change the role of or remove someone with this role: OWNER any, ADMIN only MEMBER and VIEWER, others none); `Owners.requireOneLeft(long ownersBefore, Role targetBefore, @Nullable Role targetAfter)` throwing `LastOwnerException` (`targetAfter` null means the target leaves). `NotAllowedException(Action)` gets a readable message per action, such as "Your role does not allow changing this household's details."

- [ ] **Step 1: Extend `PermissionsTest`** with every cell of spec 2.3 as CSV tables: `allows` for the four actions × four roles (`LEAVE` all; `MANAGE_INVITATIONS` ADMIN and OWNER); `mayAssign` 4 × 4 (16 cells); `mayManage` 4 × 4 (16 cells). Add `notAllowedMessageNamesNoEnum`: no message contains `_`.
- [ ] **Step 2: Write `OwnersTest`:** `lastOwnerCannotLeave` (1, OWNER, null); `lastOwnerCannotBeDemoted` (1, OWNER, ADMIN); `oneOfTwoOwnersCanLeave` (2, OWNER, null); `lastOwnerKeepingOwnerIsFine` (1, OWNER, OWNER); `othersAreNotCounted` (1, ADMIN, null).
- [ ] **Step 3: Close the gaps in `ArchitectureTest`** found in step 4's review: the framework-free rule covers `dev.homestock.*.domain..`; `..application..` does not depend on `dev.homestock.contract..`; classes outside the layers (base packages, `security`) do not depend on `..api..` or `..infrastructure..` of another module. Run `./gradlew :backend:test`. Expected: FAIL in `PermissionsTest` and `OwnersTest` only; if an architecture rule fails on today's code, fix the code, not the rule.
- [ ] **Step 4: Implement.** One `switch` per method, no other place with role rules.
- [ ] **Step 5:** `./gradlew :backend:test`. Expected: PASS. Commit `feat(backend): the whole permission table and the last-owner rule`.

## Task 2: Members API, with the skill

Follow `.claude/skills/add-endpoint/SKILL.md` for all three operations. Record in the ledger every step where the skill was unclear, wrong or missing something, and fix the skill in this task. Fix the two gaps step 4's review found first: what the application step does for an operation that does not start from an existing household, and that a new problem code needs a message in the web app.

**Files:**
- Modify: `contracts/openapi.yaml`, `households/application/HouseholdService.java` (or a new `MemberService.java` in the same package if it grows past one screen), `households/api/HouseholdProblems.java`, `households/domain/HouseholdRepository.java`, `households/infrastructure/JdbcHouseholdRepository.java`, `.claude/skills/add-endpoint/SKILL.md`
- Create: `households/domain/{Member.java, MemberNotFoundException.java}`, `households/api/MembersController.java`
- Test: `backend/src/integrationTest/java/dev/homestock/households/MembersApiIntegrationTest.java`, `MembershipLockIntegrationTest.java`

**Interfaces:**
- Consumes: `Permissions`, `Owners` from Task 1; `TestApi` (add `join(householdId, userId, Role)` that inserts a membership).
- Produces: operations `listMembers` (`GET /api/households/{householdId}/members` → `Member[]`), `changeMemberRole` (`PATCH …/members/{userId}`, body `MemberChange {role}` → `Member`), `removeMember` (`DELETE …/members/{userId}` → 204). Schema `Member {userId, name, role, joinedAt}`, sorted OWNER, ADMIN, MEMBER, VIEWER, then by name ignoring case. New problem codes: `member-not-found` 404, `last-owner` 409. Repository: `boolean lock(UUID householdId)` (false when there is no such household), `List<Member> members(UUID householdId)`, `Optional<Role> roleOf(UUID householdId, UUID userId)`, `long owners(UUID householdId)`, `void changeRole(UUID householdId, UUID userId, Role role)`, `void remove(UUID householdId, UUID userId)`.

- [ ] **Step 1: Contract**, as the skill says. `Member.name` is the display name from `app_user`; no email, so members do not learn each other's addresses.
- [ ] **Step 2: Tests first,** in the skill's order:
  - `everyRoleSeesMembers`; `nonMemberGets404` with the same body as an unknown household.
  - `changeRole` as a table of actor role × target role × new role, covering every cell `mayManage` and `mayAssign` refuse (403 `not-allowed`, role unchanged) and every cell they allow (200, new role).
  - `remove` as a table of actor role × target role: 403 where `mayManage` refuses, 204 where it allows.
  - `anyoneCanLeave` (VIEWER deletes themselves: 204, then 404 on the household); `adminCannotPromoteThemselves` (403).
  - `lastOwnerCannotLeave`, `lastOwnerCannotBeRemoved`, `lastOwnerCannotDemoteThemselves`: 409 `last-owner`, nothing changes; `secondOwnerMayDemoteTheFirst`.
  - `unknownTargetGets404` (`member-not-found`); `unknownRoleGives400` (`"owner"`, `"GUEST"`, missing: `invalid-request`).
  - `MembershipLockIntegrationTest`: two OWNERs leave at once, 20 rounds, using two threads released together: each round exactly one 204 and one 409, one OWNER left. Two OWNERs remove each other at once: one 204, the other 404 (by then not a member), one OWNER left.
  Run `just test-java`. Expected: FAIL.
- [ ] **Step 3: Implement.** Order in every change: `lock` (false → 404), caller's role (none → 404), target's role (none → `member-not-found`), `mayManage`/`mayAssign` or, for leaving, `LEAVE` (→ 403), `Owners.requireOneLeft` (→ 409), write. Members come from a join of `membership` and `app_user`: both tables are in the `core` schema and only this repository reads `app_user` outside `identity`. Log `Member {} of household {} given role {} by user {}` and `Member {} left household {}` / `removed from household {} by user {}`.
- [ ] **Step 4:** `just lint-java test-java` and `just test-fast-tooling`. Expected: PASS. Commit `feat: list members, change their roles and remove them`, and the skill changes separately as `docs: fix gaps in the add-endpoint skill found while adding members`.

## Task 3: Members on the household page

**Files:**
- Create: `web/src/Members.tsx`, `web/src/Members.test.tsx`
- Modify: `web/src/households.ts`, `web/src/HouseholdPage.tsx`, `web/src/HouseholdPage.test.tsx`, `web/src/HouseholdForm.tsx`, `web/src/styles.css`, `web/src/testing.ts`

**Interfaces:**
- Consumes: the operations from Task 2; `getMe` for the caller's own `userId`.
- Produces: in `households.ts`, `listMembers(id)`, `changeMemberRole(id, userId, role)`, `removeMember(id, userId)` returning `Result<T>`; `mayManage(actor, target)` and `assignableRoles(actor)` mirroring Task 1 (the server stays the authority); one `problemMessage(problem)` shared by every form, with messages for `not-allowed` ("Your role does not allow this."), `household-not-found` and `member-not-found` ("This household or member no longer exists for you. Reload the page."), and `last-owner` ("A household needs an owner. Make someone else an owner first.").

- [ ] **Step 1: Tests first.** `Members.test.tsx`: `listsMembersWithRoles` (sorted as the server sends them; "(you)" after the caller's own name); `viewerAndMemberSeeNoControls`; `adminSeesControlsOnlyForMembersAndViewers` (role select offers MEMBER and VIEWER only); `ownerSeesControlsForEveryoneElse`; `changingARoleSavesIt`; `removeAsksFirst` ("Remove Ben?" with "Remove" and "Cancel"); `leaveAsksFirstAndGoesHome`; `lastOwnerSeesWhyNot` (409 → the `last-owner` message). `HouseholdPage.test.tsx`: `showsTheNewHouseholdWhenTheIdChanges` (no old name or "Saved." while loading); `ignoresALateAnswerForTheOldId`; `saveShowsNotAllowed` (403 on save shows the `not-allowed` message, not the generic one). Run `just test-web`. Expected: FAIL.
- [ ] **Step 2: Implement** after the household screen in spec 2.5: "Members" with name, role, and per row a role select and "Remove" where allowed; "Leave household" at the bottom for everyone. Confirmation inline in the row, not `window.confirm`. `HouseholdPage` resets to loading when `id` changes and ignores answers that arrive after cleanup.
- [ ] **Step 3:** `just lint-web test-web`. Expected: PASS. Commit `feat(web): see and manage members, and leave a household`.

## Task 4: End to end and by hand

**Files:**
- Create: `e2e/test_members.py`

- [ ] **Step 1: Write `test_members.py`** through Traefik and the BFF: `owner_is_listed` (Anna creates a household and sees herself as OWNER); `non_member_gets_404` (Ben, on the members of Anna's household); `last_owner_cannot_leave` (409 `last-owner`, Anna still listed). Run `just test-e2e`. Expected: PASS.
- [ ] **Step 2: By hand** with `just up`: Anna creates a household. Ben signs in once, so that he exists; then add him as MEMBER with `psql` (invitations come in 5b). Anna sees Ben, makes him VIEWER, then ADMIN, removes him, and cannot leave as the last OWNER. At 360 px nothing overflows.
- [ ] **Step 3:** `just lint test`. Expected: PASS. Commit `test: members end to end`.

Then: independent review of the whole branch, one fix pass, `prepare-pr`.

## Not in this step

- Invitations, emails, the invitation page, skill `add-migration`: step 5b.
- From step 4's review, still deferred: every API call writes the user row; generated files linger until `gradle clean`; gaps in the protected-files hook; `check_migrations.py` with an empty base; currencies such as XXX; 415 and 405 answers without a code. Step 6 looks at them with the rest of the cleanup.
