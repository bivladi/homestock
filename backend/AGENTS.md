# Backend: rules for coding agents

The Java app that owns all business data and rules. To add or change an API operation, use the `add-endpoint` skill.

## Modules and layers

Each folder under `dev.homestock` is a module: `identity`, `households`, `security`, and `contract`, which is generated. Spring Modulith checks that a module uses only the public types of another, which are those in its base package, such as `identity.CurrentUserService`.

Inside a module, layers depend inward only (`ArchitectureTest`):

| Layer | Contains | May use |
|---|---|---|
| `api` | Controllers implementing the generated interfaces, `*Problems` | application, domain, contract |
| `application` | One service per feature, `@Transactional`, logging | domain |
| `domain` | Records, rules, exceptions, repository interfaces | nothing from Spring, JDBC or the contract |
| `infrastructure` | Repositories with `JdbcClient` | domain |

## Rules

- Permission rules live only in `households.domain.Permissions`. Services check them before anything else; a non-member gets `HouseholdNotFoundException`, never 403, so nobody learns which households exist.
- Errors are Problem Details with a stable `code`: `household-not-found` 404, `not-allowed` 403, `version-conflict` 409, `invalid-household` 400 with `field`, `invalid-request` 400. New codes go into `contracts/openapi.yaml`.
- The API is generated from `contracts/openapi.yaml` into `build/generated/openapi`, package `dev.homestock.contract`. Change the contract, never the generated code.
- SQL uses `JdbcClient`. Ids come from the database with `uuidv7()`.
- Schema changes are new Flyway migrations in `src/main/resources/db/migration`. A migration on `main` is never edited.
- Logs carry ids and field names, never names, emails or tokens.

## Tests

- `src/test`: unit tests without Docker, including `ArchitectureTest` and `PermissionsTest`.
- `src/integrationTest`: Spring and Postgres in Testcontainers (`DatabaseTest`), with tokens from `TestTokens`. All tests share one database, so each test makes its own users.
