# Homestock

Homestock tracks what a household keeps (food, cleaning supplies, toiletries) across all the places you look after. It shows what you have and where, what is running low or about to expire, and what to buy. You can also ask its AI agent, which proposes changes and makes none until you approve them.

**Status:** early development, phases 0 and 1 of 4 are complete. You can sign up, create households, invite people by email and manage who has which role. You keep a list of items, label them with places, use one with a tap, see who did what and undo it. What runs low appears on a shared "to buy" list, where you order it and let it arrive. The AI agent comes next, and expiry dates later. Homestock is not online yet: you run it on your own computer. See the [roadmap](docs/high-level-design.md#13-roadmap).

<img src="docs/images/to-buy.png" width="300" alt="The tab &quot;To buy&quot; on a phone: three things to buy, and two that somebody has ordered">

## How it is built

| Part | Technology | Responsibility |
|---|---|---|
| [`web/`](web) | React, TypeScript | User interface |
| [`bff/`](bff) | Spring Cloud Gateway | Sign-in, sessions, routing |
| [`backend/`](backend) | Spring Boot | Business data and rules |
| [`agent/`](agent) | Python, FastAPI. LangGraph from phase 2 | AI agent |

Read more in the [high-level design](docs/high-level-design.md), the [architecture decisions](docs/adr) and the [specs](docs/specs).

## Getting started

You need git, Java 17 or newer, Node 26, [uv](https://docs.astral.sh/uv/), [pnpm](https://pnpm.io), [just](https://just.systems), [gitleaks](https://github.com/gitleaks/gitleaks), [Helm](https://helm.sh) and Docker. Gradle and uv download the Java and Python versions the project uses.

```bash
just setup
```

This checks your tools, turns on the git hooks and installs the dependencies.

## Run it

With Docker running:

```bash
just up
```

This builds the services and starts them with everything around them. To run the services from your IDE instead, start only the parts around them with `just infra`. Traffic then goes to the BFF on port 8083 and to the web dev server on port 5173 on your computer.

Either way you get:

| Address | What it is |
|---|---|
| http://localhost:8080 | Homestock |
| http://localhost:8081 | Keycloak, which handles sign-in. Admin: `admin`, password `homestock-local-only` |
| http://localhost:8025 | Mailpit, an inbox for every email the stack sends. Nothing leaves your computer |

There are two demo users, `anna@example.com` and `ben@example.com`, both with the password `homestock-local-only`. Postgres listens on port 5432.

### Try it

1. Open http://localhost:8080 and sign in as Anna.
2. Create a household. On its tab "Settings", invite `ben@example.com`.
3. Open the email in Mailpit at http://localhost:8025, and copy its link.
4. Open the link in a private window, so that Anna stays signed in, and sign in as Ben.
5. Accept. Ben is now a member, and Anna sees him after reloading her page.
6. On the tab "Items", add an item with an amount of 2 as Ben. Its minimum is 2 as well.
7. Tap `−` next to it as Anna. One is left, so it appears on the tab "To buy".
8. Tap "Ordered" there as Anna, and say how many. Ben sees who ordered it, and taps "Arrived" when it is there. The amount goes up.
9. The tab "Activity" says who did what. Most of it can be undone.
10. On the tab "Settings", tap "Delete…" as Anna and type the name of the household. It is gone, for Ben as well.

To see how a new person joins, invite an address that has no account, such as `kim@example.com`, to a household and choose "Register" after opening the link. Keycloak's email to confirm the address arrives in Mailpit too. Copy its link as well, and open it in the same private window within 24 hours.

### Stop it

`just down` stops the stack and keeps the users and the database. It empties the inbox. `just infra-reset` deletes the data, which you need after changing the Keycloak realm or the database setup in [`deploy/compose/`](deploy/compose), because both are read only on the first start. For example, the link to confirm an address is valid for 24 hours only in a stack that was first started after that change.

If a port is already in use, choose another one, for example `POSTGRES_PORT=5433 just infra`. The variables are in [`compose.yaml`](deploy/compose/compose.yaml). Set them the same way every time. After changing `HOMESTOCK_PORT`, also run `just infra-reset`, because Keycloak stores that address on its first start and refuses to sign in from another one.

### Run it on a server

The [runbook](docs/runbooks/server.md) says how to run Homestock in k3s on one server, with test data only until there are backups (phase 3). `just cluster` tries the same on your computer, at https://homestock.localhost:28443.

## Commands

| Command | Does |
|---|---|
| `just up` | Build and start the whole application |
| `just infra` | Start only the parts around the services |
| `just lint` | All checks without tests |
| `just test-fast` | Unit tests, without Docker |
| `just test` | All tests. Docker must be running |
| `just e2e` | Only the end-to-end tests, in a separate copy of the application. The first run downloads a browser of about 100 MB |
| `just format` | Format everything |

Run `just` to see all commands, including those for a single project.

## Contributing

The commit hook refuses secrets and badly formatted files. The push hook runs lint and unit tests for the projects you changed. The rules for people and coding agents are in [AGENTS.md](AGENTS.md). [docs/process.md](docs/process.md) describes how a change goes from spec to merge.

Every pull request is also checked for security flaws and vulnerable libraries. Part of that is set on GitHub, not in this repository. A copy of the project needs the same settings:

- Dependabot alerts and security updates are on.
- CodeQL runs with its default setup and the extended set of queries.
- The rules for `main` require a pull request, the `ci` check, and no CodeQL errors or security findings rated high or critical.

## Licence

[Apache 2.0](LICENSE)
