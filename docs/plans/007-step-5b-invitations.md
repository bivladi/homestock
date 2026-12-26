# Step 5b: Invitations Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** An OWNER or ADMIN invites someone by email and role; the person gets an email with a link valid for 7 days that works once, signs in with the invited address, sees who invited them to which household, and joins.

**Architecture:** Invitations live in the `households` module. Sending one stores it and publishes `InvitationCreated` in the same transaction; Spring Modulith's JDBC event publication registry keeps the event until a listener has handled it (ADR 3). The listener creates a random 256-bit token, stores only its SHA-256 hash and sends the email. A failed delivery rolls the hash back and stays incomplete; a scheduled job resubmits it, each time with a new token. The link is `/invitation#token=…`; the web app moves the token into session storage, out of the address bar, while the person signs in. Preview and accept take the token in the request body. Skill `add-migration` is written from the migrations so far and used for the event table. Builds on [006-step-5a-members.md](006-step-5a-members.md).

**Tech Stack:** as in 5a, with Spring Data JPA for persistence ([ADR 5](../adr/0005-spring-data-jpa-for-business-data.md)) and ports and adapters ([ADR 6](../adr/0006-ports-and-adapters-in-the-java-app.md)), plus `spring-modulith-starter-jdbc` (Spring Modulith 2.2.0 BOM, already in the catalog) and `spring-boot-starter-mail` (Spring Boot BOM); Mailpit's HTTP API in the end-to-end tests.

**Spec:** [docs/specs/001-foundation.md](../specs/001-foundation.md): sections 2.3 (invitation rows), 2.4, 2.5 (invitation screen, pending invitations), 3.2 (`invitation`, `event_publication`, lock rule), 3.5 (invitation rows), 3.6, 3.9 (`add-migration`), 4 and step 5 of section 5; [ADR 3](../adr/0003-outbox-without-a-broker.md).

## Global Constraints

- Branch `phase-0/step-5b-invitations`, from `main` after 5a, the backend structure ([008-backend-structure.md](008-backend-structure.md)) and the web structure ([009-web-structure.md](009-web-structure.md)) were merged. Packages, folders and names follow `backend/AGENTS.md` and `web/AGENTS.md`.
- Only OWNER and ADMIN see, send and revoke invitations. ADMIN invites as MEMBER or VIEWER only; OWNER as any role. Revoking needs the same right as sending for that role (`Permissions.mayAssign` from 5a).
- Link valid for 7 days from sending, works once. The invited email address must match the account that accepts; email addresses are compared without regard to upper and lower case.
- Cases, exactly as spec 2.4: different address → refused with a message to sign in with the invited one; expired, revoked, used or unknown → one common message "This invitation is no longer valid"; address of a member → refused when sending; address with a pending invitation → the new one replaces the old; inviter lost the right → invitation stays valid; more than 20 pending in a household → refused when sending; email server down → invitation saved, email retried.
- Only the token's SHA-256 hash is stored; a retry creates a new token. The token never appears in a URL that reaches a server, in logs, or in a database column. Logs carry ids and roles only: no email addresses, names or tokens.
- Sending, revoking and accepting lock the household row first.
- Write the test first and see it fail. Conventional Commits, no `Co-Authored-By` line. A commit that adds a skill says what prompted it.

## Review Focus

1. **The token leaking:** in logs during send, retry and accept; in the address bar or history after the invitation page loaded; in the `Referer` of anything the page loads. None of them contains it. (Tasks 4 and 6)
2. **Email addresses written differently:** `" Kim@Example.com "` is invited and `kim@example.com` accepts; inviting `KIM@example.com` again replaces the pending one instead of failing on the unique index. (Tasks 1 and 2)
3. **The same link used twice at once,** for example in two tabs: one accept succeeds, the other gets `invitation-not-valid`, and there is one membership. (Task 5)
4. **An account with the right address but an unverified email** (`email_verified` false): refused like a different address. (Task 5)
5. **A retried email:** the token from the failed attempt never works, and the one from the delivered email does. (Task 4)

---

## Task 1: Invitation rules in the domain

**Files:**
- Create in `households/domain/`: `model/EmailAddress.java`, `model/Invitation.java`, `model/InvitationToken.java`, `enums/InvitationStatus.java`, `exception/InvalidInvitationException.java`, `exception/InvitationNotValidException.java`, `exception/WrongAccountException.java`; tests in `domain/model`: `EmailAddressTest.java`, `InvitationTest.java`, `InvitationTokenTest.java`

**Interfaces:**
- Produces: `record EmailAddress(String value)`, normalised to trimmed lower case (`Locale.ROOT`), throwing `InvalidInvitationException("email")` unless it has 3 to 254 characters, exactly one `@` with text on both sides, a dot in the part after `@`, and no whitespace or control characters. `enum InvitationStatus { PENDING, ACCEPTED, REVOKED }`. `record Invitation(UUID id, UUID householdId, EmailAddress email, Role role, InvitationStatus status, UUID invitedBy, Instant expiresAt)` with `boolean usable(Instant now)` (PENDING and `now` before `expiresAt`) and `void checkAcceptableBy(@Nullable String email, boolean emailVerified, Instant now)` throwing `InvitationNotValidException` or `WrongAccountException`, in that order. `Invitation.VALID_FOR = Duration.ofDays(7)`, `Invitation.MAX_PENDING = 20`. `InvitationToken`: `static InvitationToken create()` (32 bytes from `SecureRandom`, base64url without padding), `static Optional<InvitationToken> parse(String)` (exactly 43 base64url characters), `byte[] hash()` (SHA-256), `String value()`, and a `toString()` that does not print the value.

- [ ] **Step 1: Write the tests.** `EmailAddressTest`: `normalises` (`" Kim@Example.com "` → `"kim@example.com"`); `refuses` (`""`, `"kim"`, `"kim@"`, `"@example.com"`, `"kim@@example.com"`, `"kim@localhost"`, `"k im@example.com"`, `"kim@example.com\n"`, 255 characters). `InvitationTest`: `usableWhilePendingAndNotExpired`; `notUsableAtExactlyExpiry`; `notUsableWhenRevokedOrAccepted`; `acceptableByTheSameAddressInAnyCase`; `refusesAnotherAddress` (`WrongAccountException`); `refusesAnUnverifiedAddress`; `refusesNoAddress`; `anInvalidInvitationSaysSoBeforeTheAddress` (expired and wrong address → `InvitationNotValidException`). `InvitationTokenTest`: `isRandomAnd43Characters`; `parsesWhatItCreates`; `refusesOtherShapes` (42 and 44 characters, `+` or `/`, empty); `hashIsSha256OfTheValue`; `toStringHidesTheValue`. Run `./gradlew :backend:test`. Expected: FAIL.
- [ ] **Step 2: Implement.** No Spring or JPA types; `MessageDigest` and `Base64.getUrlEncoder().withoutPadding()`.
- [ ] **Step 3:** `./gradlew :backend:test`. Expected: PASS. Commit `feat(backend): invitation rules`.

## Task 2: Send, list and revoke, with the skill

Follow `add-endpoint` for the three operations, and record its gaps in the ledger as in 5a.

**Files:**
- Create: `db/migration/V3__invitation.sql`; in `households/`: `domain/model/InvitationCreated.java`, `application/port/in/ManageInvitations.java`, `application/port/out/InvitationStore.java`, `application/service/InvitationService.java`, `adapter/out/persistence/InvitationPersistenceAdapter.java`, `adapter/out/persistence/entity/InvitationEntity.java`, `adapter/out/persistence/repository/InvitationJpaRepository.java`, `adapter/in/web/InvitationsController.java`
- Modify: `contracts/openapi.yaml`, `households/adapter/in/web/HouseholdProblems.java`
- Test: `backend/src/integrationTest/java/dev/homestock/households/InvitationsApiIntegrationTest.java`, `InvitationPersistenceIntegrationTest.java`

**Interfaces:**
- Consumes: Task 1; `Permissions.allows(role, MANAGE_INVITATIONS)`, `Permissions.mayAssign`, `HouseholdStore.lock`.
- Produces: `listInvitations` (`GET /api/households/{householdId}/invitations` → `PendingInvitation[]`, only usable ones, newest first), `sendInvitation` (`POST …/invitations`, body `NewInvitation {email, role}` → 201 `PendingInvitation`), `revokeInvitation` (`DELETE …/invitations/{invitationId}` → 204). `PendingInvitation {id, email, role, invitedBy (display name), expiresAt}`. Problem codes: `invalid-invitation` 400 with `field`, `already-member` 409, `too-many-invitations` 409, `invitation-not-found` 404. `ManageInvitations.send(UUID userId, UUID householdId, EmailAddress email, Role role) -> Invitation`, implemented by `InvitationService`, publishes `InvitationCreated(UUID invitationId)` through Spring's `ApplicationEventPublisher`. Services may use it from now on: add it to the table in `backend/AGENTS.md`.

- [ ] **Step 1: Migration `V3__invitation.sql`:** `invitation(id uuid default uuidv7() primary key, household_id uuid not null references household, email text not null, role text not null check (…four roles…), token_hash bytea unique, status text not null default 'PENDING' check (status in ('PENDING','ACCEPTED','REVOKED')), invited_by uuid not null references app_user, created_at timestamptz not null default now(), expires_at timestamptz not null)`; a unique index on `(household_id, email) where status = 'PENDING'`. `token_hash` is null until the first email is sent. Each column gets a comment in the file where its meaning is not obvious, as in V2.
- [ ] **Step 2: Tests first.** `InvitationPersistenceIntegrationTest`: a second PENDING invitation to the same address in the same household is refused by the index; a REVOKED one is not. `InvitationsApiIntegrationTest`: `viewerAndMemberGet403` on all three; `nonMemberGets404`; `ownerInvitesAsAnyRole`; `adminInvitesOnlyMembersAndViewers` (ADMIN as ADMIN or OWNER: 403); `adminCannotRevokeAnAdminInvitation`; `invitingAMemberGives409` (`already-member`, address in another case); `aNewInvitationReplacesThePendingOne` (the first is REVOKED, the list shows one); `the21stPendingGives409` (expired ones do not count); `invalidEmailGives400WithField`; `revokedInvitationLeavesTheList`; `revokingAnotherHouseholdsInvitationGives404`; `sendingPublishesInvitationCreated` (with Modulith's `@ApplicationModuleTest` `PublishedEvents`, or a test listener). Run `just test-java`. Expected: FAIL.
- [ ] **Step 3: Implement.** Order in send: lock, caller's role, `MANAGE_INVITATIONS`, `mayAssign`, already a member (a join of `membership` and `app_user` on `lower(email)`), revoke the pending one to the same address, count usable pending (`>= 20` → 409), insert with `expires_at = now() + 7 days`, publish. Log `Invitation {} to household {} as {} sent by user {}`.
- [ ] **Step 4:** `just lint-java test-java`. Expected: PASS. Commit `feat: send, list and revoke invitations`.

## Task 3: Skill `add-migration`

**Files:**
- Create: `.claude/skills/add-migration/SKILL.md`

- [ ] **Step 1: Write the skill** from `V1`–`V3` and the protected-files hook: where migrations go and how they are named (`V<n>__<what>.sql`, next free number, checked against `main` too); a migration on `main` is never changed, a new one is added; what makes a change safe for existing data (a `not null` column needs a default or a backfill in the same migration; a new unique index needs the data checked first; renaming means add, copy, then drop in a later step; `uuidv7()` defaults; comments on columns whose meaning is not obvious); the test: a repository integration test against the migrated schema, and for a change to an existing table, a test that inserts rows at the previous version (Flyway `target`) and migrates them. It ends with `just test-java` and `scripts/check_migrations.py`. Alembic gets one line: not set up yet, see "Not in this step". Under 80 lines.
- [ ] **Step 2:** `just test-fast-tooling`. Expected: PASS (`test_skills_have_name_and_description`). Commit `docs: add the add-migration skill`, saying it records repeated work.

## Task 4: Invitation emails, with the skill

Follow `add-migration` for the event table and record its gaps in the ledger; fix the skill in this task.

**Files:**
- Create: `db/migration/V4__event_publication.sql`; in `households/`: `adapter/in/event/InvitationMailing.java` (listener and retry job), `application/port/out/InvitationMailer.java`, `adapter/out/mail/SmtpInvitationMailer.java`
- Modify: `ManageInvitations.java`, `InvitationService.java`, `InvitationStore.java` and its adapter, `backend/AGENTS.md` (`adapter.in.event`), `gradle/libs.versions.toml`, `backend/build.gradle.kts`, `backend/src/main/resources/application.yaml`, `deploy/compose/compose.yaml` (backend: `HOMESTOCK_SMTP_HOST: mailpit`, `HOMESTOCK_PUBLIC_URL`), `HomestockApplication.java` (`@EnableScheduling`, `@EnableAsync`)
- Test: `backend/src/integrationTest/java/dev/homestock/households/InvitationEmailIntegrationTest.java`

**Interfaces:**
- Consumes: `InvitationCreated`, `InvitationToken`, `InvitationStore` (add `boolean storeTokenHash(UUID invitationId, byte[] hash)`, false unless PENDING).
- Produces: `ManageInvitations.deliver(UUID invitationId)`; the output port `InvitationMailer.send(EmailAddress to, String inviterName, String householdName, Role role, InvitationToken token)`, whose adapter builds the link from `homestock.public-url`; settings `homestock.public-url` (default `http://localhost:8080`), `homestock.mail-from` (default `homestock@localhost`), `homestock.invitations.retry-every` (default `PT1M`), `spring.mail.host` from `HOMESTOCK_SMTP_HOST` (default `localhost`), port 1025.

- [ ] **Step 1: Migration `V4__event_publication.sql`** with the skill: the PostgreSQL schema that `spring-modulith-events-jdbc` 2.2.0 ships (`schemas/v2/schema-postgresql.sql` in its jar; `v1` is the legacy structure), copied as it is, with a comment naming the source and version; `spring.modulith.events.jdbc.schema-initialization.enabled: false`, so Flyway alone owns the schema.
- [ ] **Step 2: Tests first,** with a fake `JavaMailSender` bean that records messages and can be told to fail the next N sends, and `homestock.invitations.retry-every: PT1S`: `sendsOneEmailWithTheLink` (to the invited address; the body names the inviter, the household and the role; the link is `{public-url}/invitation#token=` plus 43 characters whose SHA-256 is the stored hash); `retriesWithANewTokenAfterAFailure` (first send fails; within 10 s one email arrives; its token's hash is stored; the token captured from the failed attempt does not match); `aRevokedInvitationIsNotEmailed` (revoked before delivery: no email, publication completed); `logsNoTokenAndNoAddress` (`OutputCaptureExtension`: neither the token nor the address appears). Run `just test-java`. Expected: FAIL.
- [ ] **Step 3: Implement.** The listener, `@Async` and `@TransactionalEventListener` on `InvitationCreated`, only calls `ManageInvitations.deliver`. (`@ApplicationModuleListener` would start the transaction in the adapter.) `deliver`, `@Transactional` in the service: load the invitation, stop if not PENDING, create a token, `storeTokenHash`, send; an exception rolls back the hash and leaves the publication incomplete. The retry job, `@Scheduled(fixedDelayString = "${homestock.invitations.retry-every}")`, calls `FailedEventPublications.resubmit(ResubmissionOptions.defaults().withMinAge(…))` with the same duration. It takes only failed deliveries, so one that is still running is not sent twice. Set `spring.modulith.events.staleness.published`, `.processing` and `.resubmitted` to `PT5M`, because without them a delivery cut off by a crash is never retried, and SMTP timeouts of 10 seconds, so a hanging mail server fails well before that. Plain-text email, subject `{inviter} invited you to {household} on Homestock`. Log `Invitation {} emailed` and `Invitation {} not emailed, will retry`.
- [ ] **Step 4:** `just lint-java test-java` and `just test-stack`. Expected: PASS. Commit `feat: email invitations and retry failed deliveries`, and the skill fixes separately.

## Task 5: Preview and accept, with the skill

The first operations that do not start from a household the caller belongs to: this is where the skill's new guidance from 5a is tried.

**Files:**
- Modify: `contracts/openapi.yaml`, `ManageInvitations.java`, `InvitationService.java`, `InvitationStore.java` and its adapter, `InvitationsController.java`, `HouseholdProblems.java`; in `identity`: `SignedInUser.java`, `CallerClaims.java`, `CurrentUserService.java`, `TokenCaller.java`
- Test: `backend/src/integrationTest/java/dev/homestock/households/AcceptInvitationIntegrationTest.java`

**Interfaces:**
- Produces: `previewInvitation` (`POST /api/invitations/preview`, body `TokenBody {token}` (not `InvitationToken`, which would clash with the domain class) → `InvitationPreview {householdName, role, invitedBy, email}`), `acceptInvitation` (`POST /api/invitations/accept`, same body → `AcceptedInvitation {householdId}`). Problem codes: `invitation-not-valid` 404 with detail "This invitation is no longer valid", `wrong-account` 403. In `identity`, `SignedInUser` and `CallerClaims` gain `boolean emailVerified`, which `TokenCaller` reads from `email_verified` (missing means false); the controller gets it from `CurrentUser.get()`.

- [ ] **Step 1: Tests first:** `previewShowsHouseholdRoleAndInviter`; `unknownMalformedExpiredRevokedAndUsedAreAllNotValid` (one body for all five, as one parameterised test); `acceptMakesTheInvitedAddressAMember` (address in another case; role as invited; invitation ACCEPTED; the household is in the new member's list); `acceptWorksOnce`; `anotherAccountGets403` (`wrong-account`, nothing changes); `unverifiedEmailGets403`; `inviterWhoLostTheRightDoesNotMatter` (the ADMIN who sent it is made a VIEWER, then it is accepted); `alreadyAMemberKeepsTheirRole` (accept marks it ACCEPTED and changes nothing else); `twoAcceptsAtOnce` (two threads released together, 20 rounds: one 200, one `invitation-not-valid`, one membership). Run `just test-java`. Expected: FAIL.
- [ ] **Step 2: Implement.** Accept: parse the token (malformed → not valid), find by hash, lock the household, read the invitation again under the lock, `checkAcceptableBy`, add the membership unless there is one, mark ACCEPTED. Log `Invitation {} accepted by user {}`.
- [ ] **Step 3:** `just lint-java test-java`. Expected: PASS. Commit `feat: preview and accept an invitation`.

## Task 6: Invitations in the browser

**Files:**
- Create in `web/src/features/invitations/`: `Invitations.tsx`, `InvitationPage.tsx`, `invitationToken.ts`, tests next to each, and `invitationCalls.ts` with the API calls
- Modify: `web/src/features/households/HouseholdPage.tsx`, `web/src/shared/problems.ts`, `web/src/shared/permissions.ts` (`mayManageInvitations`), `web/src/app/App.tsx` and `App.test.tsx`, `web/src/app/styles.css`, `web/AGENTS.md` (the folder tree), `web/index.html` (`<meta name="referrer" content="no-referrer">`)

**Interfaces:**
- Consumes: the operations from Tasks 2 and 5; `problemMessage` from 5a, extended with `invalid-invitation`, `already-member` ("This person is already a member."), `too-many-invitations` ("This household has 20 pending invitations. Revoke one first."), `invitation-not-valid`, `wrong-account`.
- Produces: route `/invitation`, reachable signed out. `invitationToken.ts`: `takeTokenFromAddress()` (moves `#token=…` into `sessionStorage` under `homestock.invitation` and removes it from the address with `history.replaceState`), `storedToken()`, `forgetToken()`.

- [ ] **Step 1: Tests first.** `Invitations.test.tsx`: `hiddenForViewerAndMember`; `adminCanInviteOnlyMembersAndViewers`; `sendingAddsItToTheList`; `showsDaysLeft` ("5 days"); `revokeRemovesIt`; `showsTheServersMessage` (`already-member`). `InvitationPage.test.tsx`: `movesTheTokenOutOfTheAddress`; `signedOutShowsSignInThatReturnsHere` (link to `signInUrl("/invitation")`); `showsWhoInvitedToWhatAsWhat` ("Anna invited you to "Apartment" as MEMBER"); `acceptOpensTheHouseholdAndForgetsTheToken`; `notValidShowsTheCommonMessageAndForgetsTheToken`; `anotherAddressSaysWhichToUse` ("This invitation is for kim@example.com. Sign out and sign in with that address."). `App.test.tsx`: `showsTheInvitationPageSignedOut` (only `app` may import `App`, and it shows no routes to someone signed out today). Run `just test-web`. Expected: FAIL.
- [ ] **Step 2: Implement** after spec 2.5: on the household page, for ADMIN and OWNER, an "Invite" form (email, role limited to `assignableRoles`) and "Pending invitations" with address, role, days left and "Revoke". The invitation page after the sketch "Invitation".
- [ ] **Step 3:** `just lint-web test-web`. Expected: PASS. Commit `feat(web): invite people and accept an invitation`.

## Task 7: End to end and by hand

**Files:**
- Create: `e2e/test_invitations.py`; modify `e2e/conftest.py` (Mailpit at `MAILPIT_PORT`, emptied before each test with `DELETE /api/v1/messages`)

- [ ] **Step 1: Write `test_invitations.py`** through Traefik, the BFF and Mailpit: `invited_person_joins` (Anna invites `Ben@example.com` as MEMBER; the email reaches `ben@example.com`; Ben previews and accepts; his list shows the household as MEMBER; Anna sees him in the members); `link_works_once`; `another_account_is_refused` (a fresh invitation to Ben, accepted by Anna: `wrong-account`); `member_cannot_invite` (Ben as MEMBER: 403). Run `just test-e2e`. Expected: PASS.
- [ ] **Step 2: By hand** with `just up`: Anna invites Ben; in Mailpit at http://localhost:8025 the email has the link; opening it signed out leads through sign-in back to the invitation, the address bar shows no token; Ben accepts and lands on the household. Stop Mailpit, invite again, start it: the email arrives within two minutes. At 360 px nothing overflows.
- [ ] **Step 3:** `just lint test`. Expected: PASS. Commit `test: invitations end to end`.

Then: independent review of the whole branch, one fix pass, `prepare-pr`.

## Not in this step

- Signing up as a new user through the invitation, with email verification read from Mailpit, is the gate scenario of step 6, which moves the end-to-end suite to Playwright.
- Alembic for the `ai` schema (spec 3.2): the Python service has no database access yet, and there is nothing to migrate before phase 2. It is set up with the first AI table, and `add-migration` gains its Alembic part then.
- Cleaning up completed event publications: there are a few per invitation; phase 1 decides when the audit trail and other events arrive.
