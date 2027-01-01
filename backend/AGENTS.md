# Backend: rules for coding agents

The Java app that owns all business data and rules. To add or change an API operation, use the `add-endpoint` skill.

## Modules

Each folder under `dev.homestock` is a module: `identity`, `households`, `inventory`, `security`, `text`, and `contract`, which is generated. A module uses only what another publishes: the types in its base package, or a package marked with `@NamedInterface`, such as `identity.application.port.in` with `CurrentUser`, or a single port with that annotation (`modulesUseOnlyEachOthersPublicTypes`). `security` is configuration only, and `text` holds the rules for names; both have no ports.

A module that keeps data of a household asks `HouseholdAccess` first, the one input port that `households` publishes. Its exceptions become answers in `CommonProblems`, for the controllers of every module. `inventory`, with items and places, is the example.

An item has an amount and a record of every change of it, which must always agree ([ADR 7](../docs/adr/0007-an-amount-and-a-record-of-every-change.md)). `Effects` says what a change does. The locks are taken in the order household, item, entry of the list, and nothing reads an item or entry before locking it. A tap, an undo and any change of an entry leave out the household. Adding something locks it. Deleting the household locks it, then all its items in the order of their ids.

The "to buy" list follows the items: after every change of an item, in the same transaction, the service calls `LowItems.check`, which adds or removes the entry of the app. Whoever writes the entry of an item holds the lock of that item. `households` shows how much there is to buy without knowing the list: it publishes the output port `ToBuyCounts`, and `inventory` implements it. Deleting a household works the same way: **a module with data of a household implements `HouseholdContents`** and deletes it there, or the household cannot be deleted. `nothingIsLeft` finds forgotten tables that have a `household_id`.

## Ports and adapters

`households`, `identity`, `inventory` and every new module have this structure ([ADR 6](../docs/adr/0006-ports-and-adapters-in-the-java-app.md)). Other packages fail the build (`everyClassHasAPlace`). The names in brackets are tests in `ArchitectureTest`.

```text
adapter
├── in.web                 controllers for the generated interfaces, *WebMapper, *Problems
├── in.event               listeners and jobs, such as InvitationMailing
├── out.persistence        *PersistenceAdapter: implements a store with Spring Data
│   ├── entity             JPA entities and their ids
│   └── repository         Spring Data interfaces
└── out.<technology>       other output adapters, such as security.TokenCaller, mail
application
├── port.in                input ports: what the module offers
│   ├── command            records for what is asked, such as AddItem
│   └── view               records for what is answered, such as ItemView
├── port.out               output ports: what the module needs
└── service                one per feature: checks permissions, logs, starts the transaction; *Views
domain
├── model                  records
├── enums
├── exception
└── policy                 rules, such as Permissions
```

| Package | May use, besides itself and the JDK | Test |
|---|---|---|
| `domain` | `text`, `@Nullable` | `domainUsesOnlyTheDomain`, `domainIsSplitByKind` |
| `application.port.in`, `.command`, `.view` | `domain.enums`, `domain.exception`, `@Nullable`, `@NamedInterface` | `inputPortsKeepTheirRecordsApart`, `portsAreInterfacesOrRecords`, `webAndInputPortsKnowNoDomainModel` |
| `application.port.out` | `domain`, `@Nullable`, `@NamedInterface` | `portsAreInterfacesOrRecords` |
| `application.service` | the module's ports, `domain`, `@Service`, `@Transactional`, `ApplicationEventPublisher`, SLF4J, MapStruct | `applicationUsesNoAdapterContractOrDatabase`, `applicationReadsNoSecurityContext` |
| `adapter.in.web` | `application.port.in`, `domain.enums`, `domain.exception`, the contract, Spring Web, MapStruct, published ports of other modules | `controllersCallInputPorts`, `webAdaptersUseNoPersistence`, `webAndInputPortsKnowNoDomainModel` |
| `adapter.in.event` | `application.port.in`, `domain`, Spring events, scheduling and Modulith | `controllersCallInputPorts` |
| `adapter.out.*` | `application.port.out`, `domain`, its own technology | `outputAdaptersCallNothingInward` |

- **Transactions** start in `application.service`, one per use case. Every persistence adapter carries `@Transactional(propagation = Propagation.MANDATORY)`, so a call without a transaction fails (`persistenceAdaptersNeedATransaction`). An annotation that contains `@Transactional`, such as `@ApplicationModuleListener`, is allowed only in services.
- **Entities and Spring Data interfaces** are `public` only for their adapter. Nothing outside `adapter.out.persistence` uses them (`entitiesAndSpringDataStayInPersistence`).
- **Records of the input ports** keep changes of the domain away from the controllers ([ADR 8](../docs/adr/0008-input-ports-have-their-own-records.md)). What is asked is in `command` and named after it (`AddItem`). What is answered is in `view` and ends in `View` (`ItemView`), except `SignedInUser`. A single value gets no record. The service builds domain values from what is asked itself, first thing in the method, because their constructors check the rules.
- **Mappers** are interfaces that MapStruct implements while compiling, into `build/generated`. `*Views` in `application.service` turns domain models into views, and `*WebMapper` in `adapter.in.web` translates between the ports and the contract. A field without a counterpart fails the build, in a `*WebMapper` also one that is not used. Mappers hold no rules. An `expression` may only call a method of the domain.
- **Visibility:** ports and domain types are `public`. Controllers, services and adapters are not.
- **Names:** an input port says what a person can do with a feature (`ManageMembers`), one port per feature. An output port that keeps data ends in `Store`, its adapter in `PersistenceAdapter`, and a Spring Data interface in `JpaRepository`.
- **Class names in JPQL** (`select new …`) are text. The compiler does not check them, but the app does not start when one is wrong.

No test checks the names (except `PersistenceAdapter`), the visibility, that a service starts one transaction per use case, or whether services and adapters use a library outside the table: their tests only refuse what would break the structure.

## Rules

- Permission rules live only in `households.domain.policy.Permissions`. Services check them before anything else in the database. Only a wrong value in the request is refused earlier, for everybody alike (`InvalidRequestsIntegrationTest`). A non-member gets `HouseholdNotFoundException`, never 403, so nobody learns which households exist.
- Errors are Problem Details with a stable `code`: `household-not-found` 404, `not-allowed` 403, `version-conflict` 409, `invalid-household` 400 with `field`, `invalid-request` 400. The full list is in the contract. New codes go into `contracts/openapi.yaml`.
- The API is generated from `contracts/openapi.yaml` into `build/generated/openapi`, package `dev.homestock.contract`. Change the contract, never the generated code.
- Persistence adapters use Spring Data JPA ([ADR 5](../docs/adr/0005-spring-data-jpa-for-business-data.md)): method names or JPQL, never SQL or JDBC (`noClassTalksToTheDatabaseThroughJdbc`). Tests may use `JdbcClient` to prepare data.
- Ids and creation times come from the database: `uuidv7()` and `now()` as column defaults, `@Generated` on the field.
- Hibernate only checks the schema (`ddl-auto: validate`). A new column needs a migration and a field.
- Schema changes are new Flyway migrations in `src/main/resources/db/migration`. A migration on `main` is never edited.
- Logs carry ids and field names, never names, emails or tokens.
- Work that may fail outside the database, such as an email, follows an event ([ADR 3](../docs/adr/0003-outbox-without-a-broker.md)): the service publishes it in its transaction, and an `@Async @TransactionalEventListener` in `adapter.in.event` calls an input port. Spring Modulith keeps the event until that call succeeds. The event holds ids only, because it is stored as text. Its class name and the listener's are stored too: renaming one loses the events that still wait.
- An error of a mail server can repeat the address and the text of the email. Never log it or keep it as a cause.

## Tests

- `src/test`: unit tests without Docker, including `ArchitectureTest` and `PermissionsTest`.
- `src/integrationTest`: Spring and Postgres in Testcontainers (`DatabaseTest`), with tokens from `TestTokens`. All tests share one database, so each test makes its own users.
