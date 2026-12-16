# Homestock

Homestock tracks what a household keeps (food, cleaning supplies, toiletries) across all the places you look after. It shows what you have and where, what is running low or about to expire, and what to buy. You can also ask its AI agent, which proposes changes and makes none until you approve them.

**Status:** early development, phase 0 of 4. The projects build and are tested, but there is nothing to use yet. See the [roadmap](docs/high-level-design.md#13-roadmap).

## How it is built

| Part | Technology | Responsibility |
|---|---|---|
| [`web/`](web) | React, TypeScript | User interface |
| [`bff/`](bff) | Spring Cloud Gateway (planned) | Sign-in, sessions, routing |
| [`backend/`](backend) | Spring Boot | Business data and rules |
| [`agent/`](agent) | Python, FastAPI, LangGraph (planned) | AI agent |

Read more in the [high-level design](docs/high-level-design.md), the [architecture decisions](docs/adr) and the [specs](docs/specs).

## Getting started

You need git, Java 17 or newer, Node 26, [uv](https://docs.astral.sh/uv/), [pnpm](https://pnpm.io), [just](https://just.systems), [gitleaks](https://github.com/gitleaks/gitleaks) and Docker. Gradle and uv download the Java and Python versions the project uses.

```bash
just setup
```

This checks your tools, turns on the git hooks and installs the dependencies.

## Commands

| Command | Does |
|---|---|
| `just lint` | All checks without tests |
| `just test-fast` | Unit tests, without Docker |
| `just test` | All tests |
| `just format` | Format everything |

Run `just` to see all commands, including those for a single project.

## Contributing

The commit hook refuses secrets and badly formatted files. The push hook runs lint and unit tests for the projects you changed. The rules for people and coding agents are in [AGENTS.md](AGENTS.md).

## Licence

[Apache 2.0](LICENSE)
