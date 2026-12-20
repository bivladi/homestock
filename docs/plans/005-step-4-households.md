# Step 4: Households Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A signed-in person creates a household in the browser, sees their households with their role in each, opens one, and, as ADMIN or OWNER, changes its name, timezone or currency.

**Architecture:** `contracts/openapi.yaml` describes the Java API. Gradle generates Java interfaces and records from it, and pnpm generates TypeScript types for a small typed client; neither is committed. The backend gets its first business module, `households`, with the layers `api`, `application`, `domain` and `infrastructure`; permission rules are plain domain code in one class. Architecture tests hold the module and layer boundaries. A Claude Code hook and a CI check protect generated code and migrations already on `main`. The skill `add-endpoint` is written from this work and then used to add the last endpoint.

**Tech Stack:** OpenAPI 3.1, openapi-generator `spring` (interfaces only, records, Jackson 3), Spring JDBC (`JdbcClient`, as in step 3), Flyway, Spring Modulith and ArchUnit for boundaries; openapi-typescript with openapi-fetch, React Router; Python for the hook and the CI check.

**Spec:** [docs/specs/001-foundation.md](../specs/001-foundation.md): sections 2.2, 2.3 (the rows for viewing and changing details), 2.5 (home and household screens), 3.2, 3.5, 3.8, 3.9 (protected-files hook, `add-endpoint`), 4 and step 4 of section 5.

## Global Constraints

- Branch `phase-0/step-4-households`, from `main` after step 3 was merged (9ea6798).
- Roles: `VIEWER`, `MEMBER`, `ADMIN`, `OWNER`. Every role may view a household; only `ADMIN` and `OWNER` change name, timezone or currency.
- Name: 1 to 80 characters, not necessarily unique. Timezone: preset from the browser. Currency: ISO 4217 code, preset to `EUR`.
- A person who is not a member gets 404 for that household. A member without the right role gets 403.
- Errors are Problem Details (RFC 9457) with a stable `code`. `PATCH` carries the household's `version`; an outdated version gives 409.
- Ids are UUIDv7 from the database (`uuidv7()`). The domain layer uses no Spring or JDBC types.
- Generated code is git-ignored, never edited, rebuilt from `contracts/` in every build.
- Household changes are logged with ids and changed field names only: no names, emails or tokens in logs.
- The layout works from 360 px wide. Controls a user may not use are hidden; the server still checks every action.
- Write the test first and see it fail. Commit messages follow Conventional Commits, without a `Co-Authored-By` line. A commit that adds a skill or hook says what prompted it.

**Pinned versions** (checked 2026-12-18, each at least 7 days old): openapi-generator Gradle plugin `7.28.0`, Spring Modulith `2.2.0` (BOM), ArchUnit `1.5.1`, openapi-typescript `7.13.0`, openapi-fetch `0.17.0`, react-router `8.5.4` (8.5.5 is only 2 days old).

**Generator settings** (`spring`, all verified in the 7.28.0 docs): `interfaceOnly=true`, `useSpringBoot4=true`, `useJackson3=true`, `useRecords=true`, `useTags=true`, `useResponseEntity=true`, `openApiNullable=false`, `useBeanValidation=true`, `documentationProvider=none`, `annotationLibrary=none`, `skipDefaultInterface=true`. API and model package: `dev.homestock.contract`, one flat package, so Spring Modulith sees it as a module whose whole content is public.

## Review Focus

1. **Names that look valid but are not:** only spaces, 80 versus 81 characters counted as people count them (emoji are one character). Blank or 81 is refused with 400 and the field named; 80 emoji are accepted. (Task 2)
2. **Not revealing a household:** a non-member and an unknown id get the same 404 body. (Task 3)
3. **Two people editing at once:** the second save with the old version gets 409 and changes nothing. (Task 7)
4. **A timezone or currency the server does not know,** such as `Mars/Base` or `eur`: 400 with the field named, and the form shows it. (Tasks 2 and 4)
5. **A VIEWER or MEMBER** sees no edit controls, and a crafted `PATCH` from them gets 403. (Task 7)

---

## Task 1: Contract and generated code

**Files:**
- Create: `contracts/openapi.yaml`, `web/src/client.ts`
- Modify: `gradle/libs.versions.toml`, `backend/build.gradle.kts`, `build-logic/.../homestock.java-conventions.gradle.kts`, `identity/api/MeController.java`, `web/package.json`, `web/src/api.ts`, `web/eslint.config.js`, `web/.prettierignore`, `.gitignore`, `justfile`, `.github/workflows/ci.yml`
- Test: existing `MeApiIntegrationTest`, `web/src/api.test.ts`; new `tests/test_contract.py`

**Interfaces:**
- Produces: the Java interface `dev.homestock.contract.MeApi` and records in `dev.homestock.contract`; `web/src/generated/api.ts` (types `paths`, `components`); `client` in `web/src/client.ts`, an `openapi-fetch` client whose middleware adds `X-XSRF-TOKEN` to every non-GET call and sends the user to sign in on 401 (the behaviour `apiFetch` has today).

- [ ] **Step 1: Write the tooling test** `tests/test_contract.py`: `test_generated_code_is_ignored` (git check-ignore accepts `web/src/generated/api.ts` and `backend/build/generated/x.java`), `test_contract_describes_the_java_api` (the YAML parses, is OpenAPI 3.1, and has the paths `/api/me`, `/api/households`, `/api/households/{householdId}`, each response 4xx refers to the schema `Problem`). Run `just test-fast-tooling`. Expected: FAIL, no contract.
- [ ] **Step 2: Write `contracts/openapi.yaml`.** Tags `me` and `households`. Schemas: `Me {id, name, email, client}`; `Role` enum; `HouseholdSummary {id, name, role}`; `Household {id, name, timezone, currency, version, role}`; `NewHousehold {name, timezone, currency}` with `minLength: 1`, `maxLength: 80` on name, `pattern: '^[A-Z]{3}$'` on currency; `HouseholdChanges {version, name?, timezone?, currency?}`; `Problem {type, title, status, detail, code, field?}`. Operations: `getMe`, `listHouseholds`, `createHousehold` (201, `Location`), `getHousehold`. `updateHousehold` is added in Task 7, with the skill.
- [ ] **Step 3: Generate Java.** Plugin `org.openapi.generator` in `backend/build.gradle.kts` with the settings above, output `build/generated/openapi`, added to the main source set, `compileJava` depends on it. Add `spring-boot-starter-validation`. In the conventions, Error Prone skips `.*/build/generated/.*` (comment: generated code is not ours to fix). `MeController` implements `MeApi`. Expected: `MeApiIntegrationTest` still passes.
- [ ] **Step 4: Generate TypeScript.** Scripts: `generate` = `openapi-typescript ../contracts/openapi.yaml -o src/generated/api.ts`; `build`, `typecheck`, `lint` and `test` run `pnpm generate` first. ESLint and Prettier ignore `src/generated`. `getMe` uses `client`. Expected: `just lint-web test-web` pass; `api.test.ts` still passes and gains `addsTheCsrfHeaderToChanges` for `client`.
- [ ] **Step 5:** `.gitignore` adds `web/src/generated/`. Run `just lint test-fast` and `just test-java`. Expected: PASS. Commit `build: generate the java and web api code from one contract`.

## Task 2: Household domain and boundaries

**Files:**
- Create in `backend/src/main/java/dev/homestock/households/domain/`: `Role.java`, `Action.java`, `Permissions.java`, `HouseholdDetails.java`, `InvalidHouseholdException.java`
- Move: `identity/application/CurrentUserService.java` to `identity/CurrentUserService.java` (the identity module's public API)
- Create tests: `backend/src/test/java/dev/homestock/households/domain/PermissionsTest.java`, `HouseholdDetailsTest.java`, `backend/src/test/java/dev/homestock/ArchitectureTest.java`
- Modify: `gradle/libs.versions.toml`, `backend/build.gradle.kts` (Modulith BOM, `spring-modulith-starter-test`, `archunit-junit5`)

**Interfaces:**
- Produces: `enum Role { VIEWER, MEMBER, ADMIN, OWNER }`; `enum Action { VIEW, CHANGE_DETAILS }` (step 5 adds the rest); `final class Permissions { static boolean allows(Role role, Action action) }`; `record HouseholdDetails(String name, String timezone, String currency)` whose constructor strips the name and throws `InvalidHouseholdException(String field)` with field `name`, `timezone` or `currency`.

- [ ] **Step 1: Write `PermissionsTest`** as a table with every cell of these two rows of spec 2.3: `VIEW` allowed for all four roles; `CHANGE_DETAILS` allowed for `ADMIN` and `OWNER` only.
- [ ] **Step 2: Write `HouseholdDetailsTest`:** `stripsTheName` (`"  Home "` → `"Home"`); `refusesABlankName` (`""`, `"   "`); `countsCharactersAsPeopleDo` (80 × `"🏠"` accepted, 81 × `"a"` refused); `refusesAnUnknownTimezone` (`"Mars/Base"`, `"+03:00"`); `acceptsARegionTimezone` (`"Europe/Berlin"`, `"UTC"`); `refusesAnUnknownCurrency` (`"eur"`, `"EURO"`, `"XYZ"`); `acceptsEur`. Each refusal names its field.
- [ ] **Step 3: Write `ArchitectureTest`:** `ApplicationModules.of(HomestockApplication.class).verify()`; `households.domain` depends on nothing in `org.springframework..`, `java.sql..` or `dev.homestock.contract..`; `api` → `application` → `domain`, `infrastructure` → `domain`, and nothing depends on `api` or `infrastructure`. Run `./gradlew :backend:test`. Expected: FAIL, types missing.
- [ ] **Step 4: Implement.** Timezones: `ZoneId.getAvailableZoneIds()`. Currencies: `[A-Z]{3}` and `Currency.getAvailableCurrencies()`. Name length: `codePointCount`. Move `CurrentUserService` so the households module may use it.
- [ ] **Step 5:** `./gradlew :backend:test`. Expected: PASS. Commit `feat(backend): household roles, permissions and rules`.

## Task 3: Create, list and view, in Java

**Files:**
- Create: `db/migration/V2__household.sql`; `households/domain/{Household.java, HouseholdSummary.java, HouseholdRepository.java, HouseholdNotFoundException.java, NotAllowedException.java}`; `households/application/HouseholdService.java`; `households/infrastructure/JdbcHouseholdRepository.java`; `households/api/{HouseholdsController.java, HouseholdProblems.java}`
- Test: `backend/src/integrationTest/java/dev/homestock/households/HouseholdsApiIntegrationTest.java`, `HouseholdRepositoryIntegrationTest.java`

**Interfaces:**
- Consumes: `HouseholdDetails`, `Permissions`, `Role`, `Action`, `CurrentUserService`, the generated `HouseholdsApi`.
- Produces: `HouseholdService.create(UUID userId, HouseholdDetails details) -> Household` (one transaction: household plus OWNER membership); `list(UUID userId) -> List<HouseholdSummary>` ordered by name, with `record HouseholdSummary(UUID id, String name, Role role)` in the domain; `get(UUID userId, UUID householdId) -> Household` with the caller's role, throwing `HouseholdNotFoundException` for a non-member. `record Household(UUID id, String name, String timezone, String currency, long version, Role role)`. Problem codes: `household-not-found` 404, `not-allowed` 403, `version-conflict` 409, `invalid-household` 400 with `field`, `invalid-request` 400.

- [ ] **Step 1: Write `HouseholdsApiIntegrationTest`** with tokens from `TestTokens`: `creatorBecomesOwner` (POST → 201, `Location` `/api/households/{id}`, body role `OWNER`, version 0); `listShowsOwnHouseholdsWithRole` (Anna's two, sorted by name; Ben sees none); `nonMemberGets404` and `unknownIdGets404`, with the same body, code `household-not-found`; `invalidNameGives400WithField` (code `invalid-household`, field `name`); `malformedBodyGives400` (code `invalid-request`); `callWithoutTokenGets401`.
- [ ] **Step 2: Write `HouseholdRepositoryIntegrationTest`:** a membership needs an existing household and user (foreign keys), and `role` accepts only the four roles (check constraint). Run `just test-java`. Expected: FAIL.
- [ ] **Step 3: Migration `V2__household.sql`:** `household(id uuid default uuidv7() primary key, name varchar(80) not null, timezone text not null, currency char(3) not null, version bigint not null default 0, created_at timestamptz not null default now())`; `membership(household_id uuid references household, user_id uuid references app_user, role text not null check (role in (...)), joined_at timestamptz not null default now(), primary key (household_id, user_id))`.
- [ ] **Step 4: Implement** the repository with `JdbcClient`, the service (`@Transactional`, logs `Household {} created by user {}`), the controller implementing `HouseholdsApi`, and `HouseholdProblems` (`@RestControllerAdvice` limited to the households module) mapping each exception to its code.
- [ ] **Step 5:** `just lint-java test-java`. Expected: PASS. Commit `feat(backend): create, list and view households`.

## Task 4: Home and household pages

**Files:**
- Create: `web/src/households.ts`, `web/src/Home.tsx`, `web/src/HouseholdPage.tsx`, `web/src/CreateHousehold.tsx`, `web/src/Layout.tsx`, `web/src/styles.css`, tests next to each
- Modify: `web/src/App.tsx`, `web/src/main.tsx`, `web/package.json` (react-router)

**Interfaces:**
- Consumes: `client` from Task 1.
- Produces: routes `/` (home) and `/households/:id`; `listHouseholds()`, `createHousehold(input)`, `getHousehold(id)` in `households.ts`, each returning data or a `Problem`.

- [ ] **Step 1: Write the tests:** `Home.test.tsx`: `showsHouseholdsWithRoles`; `showsTheCreateFormWhenThereAreNone`; `newOpensTheCreateForm`. `CreateHousehold.test.tsx`: `presetsTimezoneFromBrowserAndEur`; `refusesABlankNameBeforeSending`; `showsTheServersMessageForAField` (a 400 with field `timezone`); `opensTheNewHousehold` (goes to `/households/{id}`). `HouseholdPage.test.tsx`: `showsDetailsAndOwnRole`; `showsNotFoundFor404` ("This household does not exist, or you are not a member of it."). Run `just test-web`. Expected: FAIL.
- [ ] **Step 2: Implement** the pages after the sketches in spec 2.5. Header: "Homestock", the user's name and "Sign out". Timezone: a select of `Intl.supportedValuesOf("timeZone")`, preset to `Intl.DateTimeFormat().resolvedOptions().timeZone`. Currency: a select of `Intl.supportedValuesOf("currency")`, preset to `EUR`. Plain CSS, one column below 600 px.
- [ ] **Step 3:** `just lint-web test-web`. Expected: PASS. Commit `feat(web): list, create and open households`.

## Task 5: Protected-files hook and its CI check

**Files:**
- Create: `.claude/hooks/protected_files.py`, `scripts/check_migrations.py`, `tests/test_protected_files.py`, `tests/test_check_migrations.py`
- Modify: `.claude/settings.json`, `scripts/hooks/common.py`, `.github/workflows/ci.yml`, `tests/test_workflows.py`

**Interfaces:**
- Produces: in `common.py`, `MIGRATION_DIRS = ("backend/src/main/resources/db/migration/", "bff/src/main/resources/db/migration/")` and `GENERATED_DIRS = ("backend/build/", "bff/build/", "web/src/generated/")`; `check_migrations.py --base REF` exits 1 and lists every migration that `REF...HEAD` modified, renamed or deleted.

- [ ] **Step 1: Write `test_protected_files.py`**, running the hook as Claude Code does (JSON on stdin, `PreToolUse`): `refusesEditingAMigrationOnMain` (`V1__app_user.sql`: exit 2, the message says to add a new migration); `allowsANewMigration`; `allowsAMigrationOnlyOnThisBranch`; `refusesEditingGeneratedCode` (`web/src/generated/api.ts`); `allowsOtherFiles`; `allowsWhatItCannotRead` (bad JSON, a path outside the repository).
- [ ] **Step 2: Write `test_check_migrations.py`** in a copied repository: a changed, a renamed and a deleted migration each fail with the path named; a new migration passes; other changes pass. Add `test_migrations_on_main_are_checked` to `test_workflows.py`: the tooling job checks out with `fetch-depth: 0` and runs `check_migrations.py` with the base from an environment variable, not from an expression inside `run`. Run `just test-fast-tooling`. Expected: FAIL.
- [ ] **Step 3: Implement.** The hook checks `tool_input.file_path` (or `notebook_path`) for `Edit|Write|MultiEdit|NotebookEdit`; "on main" means present at `origin/main`, else `main`; when git cannot answer, it allows the edit, because CI is the final check. Register it in `.claude/settings.json` as `PreToolUse`. CI: base is `github.event.pull_request.base.sha`, or `github.event.before` on `main`.
- [ ] **Step 4:** `just lint-tooling test-tooling`. Expected: PASS. Commit `feat: refuse edits to generated code and to migrations on main`, saying it guards a clear risk.

## Task 6: Skill `add-endpoint` and folder instructions

**Files:**
- Create: `.claude/skills/add-endpoint/SKILL.md`, `backend/AGENTS.md`, `backend/CLAUDE.md`, `web/AGENTS.md`, `web/CLAUDE.md`

- [ ] **Step 1: Write the skill** from Tasks 1 to 4, in the order spec 3.9 fixes: contract (operation, schemas, problem codes); permission tests (the cells in `PermissionsTest`, then 404 for a non-member and 403 for a role in the API test); Java (service method, controller method, problem mapping, log line); web client (a function in the feature's module returning data or a `Problem`); UI (hidden controls, tests first). It ends with `just lint test` and the commands for each part. Under 100 lines.
- [ ] **Step 2: Write the folder files** (`CLAUDE.md` imports `AGENTS.md`): backend — modules and layers, where permission rules live, problem codes, generated contract, `JdbcClient`; web — generated client, where API calls go, controls hidden by role. Each under 60 lines.
- [ ] **Step 3:** `just test-fast-tooling`. Expected: PASS (`test_skills_have_name_and_description`, `test_instruction_files_are_short`). Commit `docs: add the add-endpoint skill and folder instructions`, saying it records repeated work.

## Task 7: Change a household, with the skill

Follow `.claude/skills/add-endpoint/SKILL.md` step by step. Record in the ledger every step where the skill was unclear, wrong or missing something, and fix the skill in this task.

**Interfaces:**
- Produces: `updateHousehold` (`PATCH /api/households/{householdId}`, body `HouseholdChanges`, answer `Household`); `HouseholdService.change(UUID userId, UUID householdId, long version, HouseholdChanges changes) -> Household`; `updateHousehold(id, changes)` in `households.ts`.

- [ ] **Step 1: Tests first,** in the skill's order: `adminAndOwnerChangeDetails`; `viewerAndMemberGet403` (code `not-allowed`); `nonMemberGets404`; `staleVersionGets409AndChangesNothing` (code `version-conflict`); `versionGoesUpByOne`; `emptyChangeKeepsTheVersion`; `invalidTimezoneGives400WithField`. Web: `settingsAreHiddenForViewerAndMember`; `ownerSavesChanges`; `staleVersionShowsReloadMessage` ("Someone else changed this household. Reload to see the latest version."). Expected: FAIL.
- [ ] **Step 2: Implement.** Update with `where id = ? and version = ?` and `version = version + 1`; zero rows means conflict when the household exists. Log `Household {} changed by user {}: {fields}`.
- [ ] **Step 3:** `just lint test-fast` and `just test-java`. Expected: PASS. Commit `feat: change a household's name, timezone and currency`.

## Task 8: End to end and by hand

**Files:**
- Create: `e2e/test_households.py`

- [ ] **Step 1: Write `test_households.py`** through Traefik and the BFF: `owner_creates_and_lists` (Anna creates, sees it with `OWNER`); `other_user_gets_404` (Ben); `change_without_csrf_header_is_refused` (403); `stale_version_gets_409`. Run `just test-e2e`. Expected: PASS, all 24.
- [ ] **Step 2: By hand,** with `just up` in the browser: Anna signs in, sees the create form, creates "Apartment", lands on its page, renames it; at 360 px wide nothing overflows. Ben signs in and does not see it.
- [ ] **Step 3:** `just lint test`. Expected: PASS. Commit `test: create and change households end to end`.

Then: independent review of the whole branch, one fix pass, `prepare-pr`.

## Not in this step

- Members, invitations, leaving, roles other than the creator's, the household row lock for membership changes: step 5.
- The `ai` schema's Alembic setup: step 5, with `add-migration`.
- Playwright: step 6. Until then the end-to-end suite stays on pytest.
