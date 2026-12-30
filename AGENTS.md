# Homestock: rules for coding agents

Homestock tracks household consumables across several places and has an AI agent that proposes changes for the user to approve. Read [docs/high-level-design.md](docs/high-level-design.md) before changing how parts work together. [docs/process.md](docs/process.md) says how a change goes from spec to merge.

## Folders

| Folder | Contents |
|---|---|
| `bff/` | Java gateway: login, sessions, routing. No business logic |
| `backend/` | Java app that owns all business data and rules |
| `agent/` | Python service that owns everything AI |
| `web/` | React app |
| `contracts/` | The API between `web/` and `backend/`. Both generate their types from it |
| `deploy/` | Local stack: Postgres, Keycloak, Mailpit, Traefik, and its tests. The Helm chart for a server |
| `e2e/` | Tests of the whole application, over HTTP and in a real browser |
| `build-logic/`, `gradle/` | Build rules and library versions shared by the Java projects |
| `scripts/`, `.githooks/`, `.claude/`, `.github/`, `tests/` | Repository tooling and its tests |
| `docs/specs/`, `docs/plans/`, `docs/adr/`, `docs/runbooks/` | What we build, how, why, and how to run it on a server |

`bff/` and `backend/` form one Gradle build in the root folder.

## Commands

| Command | Does |
|---|---|
| `just setup` | Prepare this computer. Run it once after cloning |
| `just up` | Build and start the whole application at http://localhost:8080 |
| `just infra` | Start only the local stack, to run the services from an IDE |
| `just down` | Stop it and keep its database |
| `just cluster`, `just test-cluster` | Run and test it in k3s on this computer, as on the server ([runbook](docs/runbooks/server.md)) |
| `just deploy <commit>` | Run a commit of `main` on the server. Only when the owner asks for it |
| `just lint` | All checks without tests |
| `just test-fast` | Unit tests, without Docker |
| `just test` | All tests. Docker must be running |
| `just format` | Format everything |

Add `-java`, `-agent`, `-web`, `-tooling`, `-stack` or `-e2e` to `lint`, `test-fast`, `test` or `format` to run one part, for example `just lint-web`.

The local stack reads the realm file and `init.sh` in `deploy/compose/` only on its first start. After changing one, `just infra-reset` is needed. It deletes all local data, so ask the user first.

## Rules

- Java owns business data and Python owns AI data. Neither reads the other's database schema.
- The browser calls only the BFF, and tokens never reach the browser.
- Nothing the agent proposes is written to business data before the user approves it.
- Write the test first and see it fail. A failing test may be committed, but not pushed.
- Never skip a failing hook with `--no-verify`. Fix the cause.
- No secrets, personal data or prompt text in code, logs or test data.
- Generated code is not edited and not committed.
- In Java, mark a value that may be null with `@Nullable` from `org.jspecify.annotations`. The build refuses unsafe use of it.
- Never silence a finding of a check without a comment that says why it is safe.
- A decision with lasting impact gets an ADR in `docs/adr/`.
- Never change `docs/high-level-design.md` without asking first. [docs/process.md](docs/process.md#changing-the-high-level-design) says when and how.
- Commit messages follow [Conventional Commits](https://www.conventionalcommits.org). They carry no `Co-Authored-By` line for an AI tool.
- A commit that adds a skill or hook says what prompted it: repeated work, a mistake or a clear risk.
