# Backend Structure: Ports and Adapters Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The packages of the Java app show its hexagonal architecture, tests enforce it, and nothing changes for a person or another service.

**Architecture:** Each business module gets `adapter`, `application` and `domain`. Controllers call input ports, one per feature; services implement them and call output ports; persistence adapters implement those. Transactions start in the services, and persistence adapters refuse to run without one. `identity` publishes its input port to other modules. This is its own pull request, built after step 5a is merged and before step 5b ([007-step-5b-invitations.md](007-step-5b-invitations.md)), whose file paths change with it.

**Tech Stack:** as today, plus the annotations of `spring-modulith-api` (from the Spring Modulith version the tests already use).

**Spec:** the five structure comments in the review of [pull request 9](https://github.com/bivladi/homestock/pull/9). They replace the layers named in [docs/specs/001-foundation.md](../specs/001-foundation.md) section 3.8, which Task 4 updates.

## Target structure

```text
dev.homestock
├── households
│   ├── adapter
│   │   ├── in.web                 HouseholdsController, MembersController, HouseholdProblems
│   │   └── out.persistence        HouseholdPersistenceAdapter, MembershipPersistenceAdapter
│   │       ├── entity             HouseholdEntity, MembershipEntity, MembershipId, MemberNameEntity
│   │       └── repository         HouseholdJpaRepository, MembershipJpaRepository
│   ├── application
│   │   ├── port.in                ManageHouseholds, ManageMembers
│   │   ├── port.out               HouseholdStore, MembershipStore
│   │   └── service                HouseholdService, MemberService
│   └── domain
│       ├── model                  Household, HouseholdDetails, HouseholdChange, HouseholdSummary, Member
│       ├── enums                  Action, Role
│       ├── exception              the six exceptions
│       └── policy                 Owners, Permissions
├── identity
│   ├── adapter
│   │   ├── in.web                 MeController
│   │   ├── out.persistence        AppUserPersistenceAdapter, entity.AppUserEntity, repository.AppUserJpaRepository
│   │   └── out.security           TokenCaller
│   ├── application
│   │   ├── port.in                CurrentUser, SignedInUser (published to other modules)
│   │   ├── port.out               AppUserStore, Caller, CallerClaims
│   │   └── service                CurrentUserService
│   └── domain.model               AppUser
└── security                       unchanged: configuration, no business rules
```

| Package | May use, besides itself and the JDK |
|---|---|
| `domain` | JSpecify's `@Nullable` |
| `application.port` | `domain`, JSpecify's `@Nullable` |
| `application.service` | `application.port`, `domain`, Spring's `@Service` and `@Transactional`, SLF4J |
| `adapter.in.web` | `application.port.in`, `domain`, the contract, Spring Web, published ports of other modules |
| `adapter.out.*` | `application.port.out`, `domain`, its own technology |
| `…persistence.entity`, `…persistence.repository` | used only from the same module's `adapter.out.persistence` |

Names: an input port says what a person can do with a feature (`ManageMembers`), an output port ends in `Store` when it keeps data, an adapter that implements one ends in `PersistenceAdapter`, and a Spring Data interface ends in `JpaRepository`.

## Global Constraints

- Branch `phase-0/backend-structure`. Start building after pull request 9 is merged, and merge `main` first.
- No change in behaviour: the contract, the database schema, log texts, problem codes and every answer stay the same. No migration.
- API, repository and lock tests change only imports and packages. A test that needs another change is a finding, not something to adjust.
- Move files with `git mv`, so their history stays readable.
- One input port per feature, not per use case (decided by the project owner).
- Transactions start in `application.service`, one per use case. Persistence adapters carry `@Transactional(propagation = Propagation.MANDATORY)` on the class.
- Every task ends green and is one commit. No `Co-Authored-By` line. A commit that changes a skill says what prompted it.

## Review Focus

1. **Class names inside JPQL strings:** `select new dev.homestock…Member(…)` is text, so the compiler does not notice a moved class. The application must fail to start, and the tests must show it. (Task 1)
2. **Two owners acting at once, and two saves with one version:** splitting the repository must keep the lock and the version check in the same transaction as the change. (Task 2)
3. **A half-created household:** creating a household and its owner now goes through two ports. If the second fails, the first must be rolled back. (Task 2)
4. **Two first requests of a new person at once:** the upsert and the read after it stay in one transaction. (Task 3)
5. **A request that finds no transaction** must fail loudly in an adapter, not run each statement on its own. (Tasks 2 and 3)

---

## Task 1: Move the classes, with the rules that keep them there

**Files:**
- Move: every class of `households` and `identity.api`, `identity.domain`, `identity.infrastructure` to the package in the target structure. `JpaHouseholdRepository` and `HouseholdRepository` go to `adapter.out.persistence` and `application.port.out` under their present names; Task 2 splits them. `AppUserRepository` goes to `identity.application.port.out`; Task 3 renames it. `CurrentUserService` stays where it is until Task 3.
- Move: `HouseholdDetailsTest` to `domain.model`, `OwnersTest` and `PermissionsTest` to `domain.policy`
- Modify: `backend/src/test/java/dev/homestock/ArchitectureTest.java`

- [ ] **Step 1: Write the rules first.** Replace the layer rules in `ArchitectureTest`:
  - `domainUsesOnlyTheDomain`: `..domain..` depends only on `..domain..`, `java..` (without `java.sql`) and `org.jspecify..`.
  - `domainIsSplitByKind`: no class sits directly in `..domain`; classes in `enums` are enums, classes in `exception` extend `RuntimeException`, and no others are.
  - `portsAreInterfacesOrRecords`: classes in `application.port..` are interfaces, or records that carry a port's data, and use only `..domain..`, `java..` and `org.jspecify..`.
  - `applicationUsesNoAdapterContractOrDatabase`: `..application..` uses nothing in `..adapter..`, `dev.homestock.contract..`, `jakarta.persistence..`, `org.hibernate..`, `org.springframework.data..`, `org.springframework.web..`.
  - `webAdaptersUseNoPersistence`: `..adapter.in..` uses nothing in `..adapter.out..` or `..application.port.out..`.
  - `entitiesAndSpringDataStayInPersistence`: classes in `..persistence.entity..` and `..persistence.repository..` are used only from `..adapter.out.persistence..`; `@Entity` classes are in `entity`, `JpaRepository` interfaces in `repository`.
  - Keep `modulesUseOnlyEachOthersPublicTypes` and `noClassTalksToTheDatabaseThroughJdbc`.
- [ ] **Step 2:** `./gradlew :backend:test`. Expected: FAIL, naming classes in the old packages.
- [ ] **Step 3: Move the classes** and correct imports and the class names in the JPQL strings. Entities, Spring Data interfaces and the methods the adapters call become `public`; everything else keeps its visibility unless the compiler needs more. In `HouseholdsController` and `MembersController`, the contract's and the domain's `Household`, `Member` and `Role` still clash: keep the fully qualified names.
- [ ] **Step 4: Prove Review Focus 1:** misspell the package in one `select new`, run `./gradlew :backend:integrationTest --tests '*HomestockApplicationTest*'`, see it fail, and restore it.
- [ ] **Step 5:** `just lint-java test-java`. Expected: PASS. Commit `refactor(backend): sort packages into adapters, ports and domain`.

## Task 2: Input and output ports for households

**Files:**
- Create: `application/port/in/ManageHouseholds.java`, `ManageMembers.java`; `application/port/out/HouseholdStore.java`, `MembershipStore.java`; `adapter/out/persistence/HouseholdPersistenceAdapter.java`, `MembershipPersistenceAdapter.java`
- Delete: `HouseholdRepository.java`, `JpaHouseholdRepository.java`
- Modify: both services, both controllers, `ArchitectureTest.java`
- Test: rename `HouseholdRepositoryIntegrationTest` to `HouseholdPersistenceIntegrationTest` and extend it

**Interfaces:**
- Produces, in `port.in`, with today's method signatures: `ManageHouseholds` (`create`, `list`, `get`, `change`) and `ManageMembers` (`list`, `changeRole`, `remove`).
- Produces `HouseholdStore`: `UUID create(HouseholdDetails details)`, `List<HouseholdSummary> listFor(UUID userId)`, `Optional<Household> findFor(UUID userId, UUID householdId)`, `boolean update(UUID householdId, long version, HouseholdDetails details)`, `boolean lock(UUID householdId)`.
- Produces `MembershipStore`: `void add(UUID householdId, UUID userId, Role role)`, `List<Member> members(UUID householdId)`, `Optional<Role> roleOf(UUID householdId, UUID userId)`, `long owners(UUID householdId)`, `void changeRole(UUID householdId, UUID userId, Role role)`, `void remove(UUID householdId, UUID userId)`. Step 5b uses `add` when someone accepts an invitation.

- [ ] **Step 1: Tests first.**
  - `ArchitectureTest.controllersCallInputPorts`: `..adapter.in..` uses nothing in `..application.service..`.
  - `ArchitectureTest.persistenceAdaptersNeedATransaction`: every class ending in `PersistenceAdapter` has `@Transactional` with `MANDATORY`, and no other class outside `application.service` has `@Transactional`.
  - `HouseholdPersistenceIntegrationTest.storesRefuseToRunWithoutATransaction`: `lock` and `roleOf` called outside a transaction throw `IllegalTransactionStateException`.
  - `HouseholdPersistenceIntegrationTest.aHouseholdWithoutAnOwnerIsNotKept`: `ManageHouseholds.create` for a user id that does not exist throws, and no household with that name is stored.

  Run `just test-java`. Expected: FAIL. The rule about other classes with `@Transactional` names `JpaAppUserRepository`; leave `identity` out of it until Task 3.
- [ ] **Step 2: Implement.** `HouseholdService.create` calls `HouseholdStore.create`, then `MembershipStore.add` with `OWNER`, and builds the `Household` with version 0. Services become package-private.
- [ ] **Step 3: Prove Review Focus 2:** remove `@Lock`, then `@Version`, see `MembershipLockIntegrationTest` and `ChangeHouseholdIntegrationTest` fail, and restore both.
- [ ] **Step 4:** `just lint-java test-java`. Expected: PASS. Commit `refactor(backend): give households input and output ports`.

## Task 3: Ports for identity

**Files:**
- Create: `identity/application/port/in/CurrentUser.java`, `SignedInUser.java` and `package-info.java`; `application/port/out/Caller.java`, `CallerClaims.java`; `adapter/out/security/TokenCaller.java`
- Move: `CurrentUserService` to `application/service`; `AppUserRepository` becomes `AppUserStore`; `JpaAppUserRepository` becomes `AppUserPersistenceAdapter`
- Modify: `MeController`, both household controllers, `ArchitectureTest.java`
- Test: `backend/src/test/java/dev/homestock/identity/application/service/CurrentUserServiceTest.java`

**Interfaces:**
- Produces `CurrentUser` (input port): `UUID id()` and `SignedInUser get()`. Both create the user, or refresh name and email, as today. `package-info.java` declares `@NamedInterface("current-user")`, so other modules may use this package and nothing else of `identity`.
- Produces `record SignedInUser(UUID id, String name, @Nullable String email, String client)`, next to the port: other modules can use only the published package, and step 5b needs the email.
- Produces `Caller` (output port): `CallerClaims claims()`, with `record CallerClaims(String issuer, String subject, @Nullable String name, @Nullable String email, String client)`. `TokenCaller` reads them from the token of the current request. It is an output adapter although a web request brings the token, because the service asks for it.

- [ ] **Step 1: Tests first.** `CurrentUserServiceTest`, with fakes for both output ports and no Spring: `aMissingOrBlankNameBecomesUnnamedUser`, `aNameIsKept`, `neverPassesTheEmailAsTheName`. In `ArchitectureTest`, apply the transaction rule from Task 2 to `identity`, and add `applicationReadsNoSecurityContext` (`..application..` uses nothing in `org.springframework.security..`). Run `./gradlew :backend:test`. Expected: FAIL.
- [ ] **Step 2: Implement.** `CurrentUserService` starts the transaction for `id()` and `get()`. It stays separate from the household use case's transaction that follows, as today. Spring Modulith's `@NamedInterface` needs `spring-modulith-api` on the compile classpath (add it to `gradle/libs.versions.toml` and `backend/build.gradle.kts`); this annotation is its only use. `portsAreInterfacesOrRecords` allows it.
- [ ] **Step 3:** `just lint-java test-java`. Expected: PASS, with `MeApiIntegrationTest.twoFirstCallsAtOnceCreateOneUser` unchanged. Commit `refactor(backend): publish the current user as identity's input port`.

## Task 4: Write it down

**Files:**
- Create: `docs/adr/0006-ports-and-adapters-in-the-java-app.md`, with the `write-adr` skill
- Modify: `backend/AGENTS.md`, `docs/specs/001-foundation.md` (3.8), `docs/high-level-design.md` (the Java app in section 3), `docs/adr/0005-spring-data-jpa-for-business-data.md`, `.claude/skills/add-endpoint/SKILL.md`, `docs/plans/007-step-5b-invitations.md`

- [ ] **Step 1: ADR 6.** Context: the code was close to hexagonal, but its packages did not show it, and controllers depended on concrete services. Decision: the target structure above. Alternatives: the four layers of spec 3.8 (fewer packages, but nothing shows what a module offers and needs); one input port per use case (exact dependencies, but 12 interfaces after step 5b, and rules shared by member changes spread out). Costs: more packages and interfaces, and entities that must be `public`, so a test guards them instead of the compiler. Look again when an input port serves callers that need only part of it.
- [ ] **Step 2: `backend/AGENTS.md`:** the package tree, what belongs in each package, the table of allowed dependencies, the naming rules and the transaction rule, each naming the `ArchitectureTest` rule that enforces it. Say what no test enforces.
- [ ] **Step 3: The other documents.** Spec 3.8 and the high-level design name the new structure and link ADR 6. ADR 5 gets one dated line under Consequences: the packages it names were replaced by ADR 6, the decision for JPA stands. `add-endpoint` names the ports, the adapters, `HouseholdStore.lock` and the transaction rule. In the 5b plan, every path and class name follows the target structure: `ManageInvitations`, `InvitationStore`, `InvitationPersistenceAdapter`, `InvitationMailer` as an output port with its adapter in `adapter/out/mail`, the listener and retry job in `adapter/in/event`, and `CurrentUser.get()` with `emailVerified` added.
- [ ] **Step 4:** search for the old names: `git grep -nE "infrastructure|households\.api|HouseholdRepository|AppUserRepository" -- backend .claude docs ':!docs/plans/00[1-6]*' ':!docs/plans/008*'`. Expected: only ADR 5 and ADR 6. Run `just lint test`. Expected: PASS. Commit `docs: describe ports and adapters in the Java app`, with the skill change in its own commit.

## Not in this plan

- `bff/`: it has no business rules, so ports would add nothing.
- `security`: configuration only.
- An input port for the agent's tools: added when those tools are built.
