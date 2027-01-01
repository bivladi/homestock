---
name: add-endpoint
description: Use when adding or changing an operation of the Java API that the web app calls, such as a new GET, POST, PATCH or DELETE under /api
---

# Add an endpoint

The order is fixed: contract, permission tests, Java, web client, UI. Each step after the contract starts with a test that fails; for the contract, the build that stops compiling is that signal. Read `backend/AGENTS.md` and `web/AGENTS.md` first.

## 1. Contract: `contracts/openapi.yaml`

- Add the operation under its path, with `operationId` (a verb and a noun, such as `updateHousehold`) and the feature's tag. The tag names the generated Java interface (`households` → `HouseholdsApi`).
- Paths name things, never actions: `/items/{itemId}`, not `/items/{itemId}/rename`. A state is a field that `PATCH` changes. Something that happens and stays, such as a change of an amount, is a thing of its own that is added with `POST`.
- A `POST` that adds something takes the `Idempotency-Key` header (`components/parameters/IdempotencyKey`) and answers 201 with `Location`. The same key again adds nothing and answers with what was added. A `PATCH` carries `version`, and an outdated one gets 409 `version-conflict`. Creating a household, inviting and changing a role are older and have neither.
- A `DELETE` answers 204 without a body, and 404 the second time. It takes no `version` and no body.
- The generated method takes header parameters before path parameters. Two UUIDs in the wrong order compile, so read the interface.
- Reuse schemas. A request body gets its own schema; field rules that need code (lengths counted as people count, known timezones) go in a `description`, not in `minLength` or `pattern`: bean validation counts emoji as two characters and would answer `invalid-request` without naming the field.
- Every 4xx refers to a shared response in `components/responses`, whose description names its problem codes. 401 has no body.
- Run `just test-fast-tooling` (`tests/test_contract.py`). Then `./gradlew :backend:compileJava` shows the controller that no longer compiles, and `pnpm --dir web typecheck` regenerates the web types. A new tag makes a new interface that nothing implements yet, so nothing stops compiling: create its controller in the feature's `adapter.in.web` package.
- Add each new method to the controller with only `throw new UnsupportedOperationException("Not built yet")`, so the tests of the next step compile and fail for the right reason.

## 2. Permission tests

- If the operation needs a new action, add it to `Action` and its cells to the table in `PermissionsTest`, exactly as the spec says. Run `./gradlew :backend:test`: the new cells fail. An existing action needs nothing here.
- In the feature's API integration test (`backend/src/integrationTest/...`), before any success case:
  - every role the spec refuses gets 403 with code `not-allowed`;
  - a non-member gets 404 with the same body as an unknown id;
  - no token gets 401.
- A rule that depends on two roles, such as who may change whose role, gets the whole table in the API test too: every actor role × target role (× new role), with the expected answer written out in the test, not taken from `Permissions`.
- Then the success cases and each problem code the contract lists. Give every test its own users with `TestApi.newPerson`: all integration tests share one database. `TestApi` also has `join`, which gives someone a role directly in the database, and `atOnce` for two calls at the same moment.

## 3. Java

- **Domain:** rules and their exceptions, no Spring, JPA or contract types (`ArchitectureTest` enforces it). Add a rule to `Permissions` only.
- **Application:** a method on the feature's input port, such as `ManageMembers`, and `@Transactional` on its implementation in the service. It takes records of `application.port.in.command`, such as `AddItem`, and returns records of `application.port.in.view`, such as `ItemView`, never domain models or contract records ([ADR 8](../../../docs/adr/0008-input-ports-have-their-own-records.md)). The service builds the domain values from them first, before the checks below, so that a wrong value is refused as `invalid-…` for everybody alike, and answers through its `*Views` mapper.
  - **In a module other than `households`:** call `HouseholdAccess` first, `requireMember` to show and the `requireMay…` method to change. The latter locks the household, so names, limits and keys need no further care. Look for the key before any other check. Add a test that sends the same key twice at once.
  - **On an item:** `ItemStore.lock` before anything reads the item, or Hibernate returns it as it was. A tap that only changes the amount calls `requireMayChangeAmounts`, which does not lock the household, and looks for the key before and after the lock of the item. Everything else locks the household first, then the item, then the entry of the "to buy" list, never in another order. After any change of an item, call `LowItems.check` with the item as it is then. Every change of an amount goes through `Effects` and is recorded in `ItemChangeStore` ([ADR 7](../../../docs/adr/0007-an-amount-and-a-record-of-every-change.md)). Add a test in which another transaction holds the item.
  - **On an entry of the list:** read only the id of its item, lock that item, then the entry, and compare the version after that. A change of status goes through `Entry` and `ShoppingRules`.
  - **In `households`, on one the caller belongs to:** load the household with the caller's role, throw `HouseholdNotFoundException` for a non-member before anything else, then check `Permissions`.
  - **On the whole household,** such as deleting it: lock it, then read the role. Other modules take part through an output port that `households` publishes, such as `HouseholdContents`, in the same transaction.
  - **A change to members** (or invitations) calls `HouseholdStore.lock` first and reads every role after it, then checks `Owners.requireOneLeft`. Add a test that runs two such changes at once.
  - **Without one yet,** such as creating a household or accepting an invitation: load what the request names (the invitation), refuse with that thing's own not-found code when it does not exist or is not the caller's to use, and check the caller's right to it before changing anything. Accepting an invitation adds a member, so it locks the household before reading the invitation and inserting the membership. To find what to lock, read only the household's id: an entity read before the lock comes back from Hibernate's cache afterwards, without what another request just changed.
- **Log line:** what happened, with the ids involved, such as `Household {} changed by user {}: {fields}` or `Member {} left household {}`. Ids, roles and field names only, never names, emails or tokens.
- **Persistence:** what the service needs goes into an output port, such as `MembershipStore`. Its `*PersistenceAdapter` implements it with an entity and a Spring Data interface per table; method names or JPQL, never SQL (ADR 5). The adapter carries `@Transactional(propagation = Propagation.MANDATORY)`: it never starts a transaction itself. A change to the household's own details relies on `@Version`, with a flush so that a conflict becomes `version-conflict`; a change to members relies on the lock instead.
- **Web adapter:** the controller implements the generated method, calls the input port and translates with its `*WebMapper`. MapStruct writes the mapper, and the build names every field that has no counterpart. The caller's id comes from `CurrentUser`. A new exception gets a handler in the feature's `*Problems` class with a stable code, and the code goes into the contract.
- A schema change is a new Flyway migration. Never edit one that is on `main`; a hook refuses it.
- Run `just lint-java test-java`.

## 4. Web client

- One function per operation in the feature's `*Calls.ts`, such as `web/src/features/members/memberCalls.ts`, returning `Result<T>`: the data, or the server's `Problem`. A role check for hiding controls goes to `web/src/shared/permissions.ts`, such as `mayChangeDetails`.
- A function that adds something takes the key from `useAddKey`, in `web/src/features/inventory/addKey.ts`, which keeps it for a repeated request and changes it with the contents.
- A `DELETE` ends with `.then(withoutBody)`, or its success looks like an unexpected answer. A 404 means that it is done only when an earlier try got no clear answer. At the first try, the person may have lost access.
- A change to the household's details sends the `version` and only the fields that changed. Member and invitation changes have no version.
- Use `client` from `web/src/shared/client.ts`; it adds the CSRF header and handles 401. Never call `fetch` directly.
- Never edit `web/src/generated/`; it comes from the contract.

## 5. UI

- Write the component tests first, with `fakeBff` from `web/src/testing/testing.ts`:
  - controls are hidden for every role that may not use them, and shown for the others: a test that something is hidden passes before the component exists, so it proves nothing alone;
  - the success path;
  - each problem the user can cause is shown in words, next to its field when the problem names one. A new problem code gets its words in `problemMessage` (`web/src/shared/problems.ts`); without them the person sees "Something went wrong".
- Then the component. Keep it usable from 360 px wide.

## Finish

- `just lint test`, which includes the end-to-end tests.
- One commit per endpoint, or one for several that share a service and tests: `feat: <what a person can do now>`.

| Part | Command |
|---|---|
| Contract | `just test-fast-tooling` |
| Java | `just lint-java test-java` |
| Web | `just lint-web test-web` |
| Through the BFF | `just test-e2e` |
