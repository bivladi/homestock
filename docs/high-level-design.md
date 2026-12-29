# Homestock: high-level design

Status: approved · 2026-12-16

This is the starting point for the system: what it does, how it is split, and the decisions that shape it. Detailed designs live in `docs/specs/`, individual decisions in `docs/adr/`.

## 1. Purpose

Homestock tracks the consumables a household keeps (food, cleaning supplies, toiletries), so that they do not run out, across all the places a person looks after, such as an apartment, a garage or an office. It answers three questions:

- What do we have, and where is it?
- What is running low, and later: what is about to expire?
- What should we buy, and what is already on its way?

Users work through a web app and through an AI agent they can chat with. The agent answers questions and proposes changes, and it changes nothing until the user approves.

### Goals

- Keep amounts and the list of what to buy accurate with little effort: using something takes one tap.
- Let several people share a household, each with a role.
- Let one person work across all their households at once.
- Make the agent safe: it has the user's permissions and no more, every change is approved, and every action is audited.
- Make the system easy to operate: one trace per request, automated deployment, tested backups.

### Not in scope for the first release

- Durable goods (tools, electronics)
- Photos, receipts and voice
- Telegram and native mobile apps
- Outgoing webhooks
- A message broker
- High availability

## 2. Key decisions

| Area | Decision | Reason |
|---|---|---|
| Services | BFF, Java modular monolith, Python AI service, React web app | Smallest split that keeps business rules and AI apart |
| Business data | Owned by Java only | One place for rules, permissions and audit |
| AI | Python owns the agent, conversations, runs, approvals, feedback and evals | Best ecosystem for agents, with its own release cycle |
| Tenancy | A user can belong to many households, with one role in each | Matches how people share homes and offices |
| Agent changes | Every change needs the user's approval | Safety and trust |
| Agent access | The agent uses MCP tools hosted by Java, with a token for the user | Same permissions and audit as a person |
| Business data access | Spring Data JPA with Hibernate, schema owned by Flyway | Little mapping code |
| Messaging | Postgres outbox with HTTP delivery, no broker | Low volume and a single consumer |
| Identity | Keycloak, standard OIDC only | Full control now, replaceable later |
| BFF | Spring Cloud Gateway, Server Web MVC variant | Spring Session JDBC is documented for servlet apps only, so the reactive variant would need Redis |
| LLM | Claude by default, behind a provider interface | Quality, without lock-in |
| Deployment | k3s on one VM with Helm, Argo CD and Terraform | GitOps at low cost, up to 50 USD a month in total |
| Repository | One public monorepo, GitHub Actions | Contracts and services change together |

## 3. Architecture

```mermaid
flowchart TB
    browser["Web app<br/>React, session cookie only"]
    traefik["Traefik<br/>TLS and routing"]
    bff["BFF<br/>Spring Cloud Gateway (Web MVC)"]
    keycloak["Keycloak<br/>OIDC, token exchange"]
    java["Java app<br/>modular monolith, MCP server"]
    python["Python AI service<br/>FastAPI, LangGraph"]
    postgres[("PostgreSQL<br/>schemas: core, ai, bff")]
    llm["LLM provider<br/>Claude by default"]
    off["Open Food Facts<br/>(later)"]
    mail["Email"]
    grafana["Grafana<br/>logs, traces, metrics"]

    browser -->|HTTPS| traefik
    traefik --> bff
    traefik -->|login pages| keycloak
    bff -->|login, token exchange| keycloak
    bff -->|"/api/*"| java
    bff -->|"/api/agent/*, SSE"| python
    python -->|MCP tools, user token| java
    java -->|events over HTTP| python
    python -->|token exchange| keycloak
    java --> postgres
    python --> postgres
    bff --> postgres
    java -.-> off
    java --> mail
    python --> llm
    bff -.->|OTLP| grafana
    java -.->|OTLP| grafana
    python -.->|OTLP| grafana
```

### Components

**Web app** (React, TypeScript). One responsive UI for desktop and mobile browsers. It holds no tokens, and it calls only the BFF. The browser goes to Keycloak directly only for the login pages.

**BFF** (Spring Cloud Gateway, Server Web MVC). Runs the OIDC login and keeps the session in Postgres behind an HTTP-only cookie. User tokens are also stored on the server, so a restart does not sign users out. For each call it exchanges the user's token for one aimed at the target service, then routes `/api/*` to Java and `/api/agent/*` to Python, including SSE streams. It holds no business logic.

**Java app** (Spring Boot, Spring Modulith). Owns all business data and rules. It is stateless and accepts only JWTs issued for it. Each business module is built from ports and adapters: controllers call its input ports, and its services reach the database through output ports ([ADR 6](adr/0006-ports-and-adapters-in-the-java-app.md)). Tests enforce the boundaries inside and between modules.

| Module | Responsibility | From |
|---|---|---|
| `households` | Users, households, memberships, roles, invitations | Phase 0 |
| `inventory` | Items, places, amounts with a record of every change, and the list of what to buy. Later also expiry dates and amounts per place | Phase 1 |
| `shopping` | The list of what to buy, as a module of its own once it outgrows `inventory`, for example with several lists or shops | Later |
| `insights` | Read models for dashboards: spending, waste, expiry | Later |
| `audit` | Append-only record of who did what, beyond the changes of items | Later |
| `agenttools` | MCP server that exposes the other modules as tools | Phase 2 |

**Python AI service** (FastAPI, LangGraph). Owns everything AI: the agent graph, conversations, runs, approvals, digests, feedback and evals. It has no access to business tables and reaches business data only through Java's tools and events. It is not exposed to the internet.

**PostgreSQL.** One instance with three schemas: `core` (Java), `ai` (Python, including LangGraph checkpoints) and `bff` (sessions and tokens). Each has its own database user and its own migrations.

### Communication

- **REST, contract first.** OpenAPI 3.1 files in `contracts/` generate the Java interfaces and the TypeScript client. CI rejects accidental breaking changes.
- **Agent to Java.** MCP tools described by JSON Schemas, also kept in `contracts/`.
- **Java to Python.** Spring Modulith stores each event in the same transaction as the change (a transactional outbox). A dispatcher delivers it over HTTP with retries, authenticated with Java's own service token. Python records the ids it has processed, so a repeated delivery has no effect.
- **When to add a broker.** When there are more consumers, much higher volume, or a need to replay events.

## 4. Domain model

The household is the tenant and the boundary for permissions. An item has one amount for the whole household, in whole things such as rolls or bottles. Places are labels that say where to look.

### Business data (Java, `core`)

| Aggregate | Key fields | Rules |
|---|---|---|
| User | identity provider and its user id, name, email | Internal id, so the identity provider can be replaced |
| Household | name, timezone, currency | At least one OWNER |
| Membership | user, household, role | One role per user and household |
| Invitation | household, role, token, expiry | Only OWNER and ADMIN can invite |
| Place | household, name | A label for items. Name unique in the household |
| Item | household, name, amount, minimum, "running low" mark, places | Amount never negative, or not counted; low when below its minimum or marked |
| ItemChange | item, who, when, kind, difference, amount after | Append-only; the amount is always the sum of its changes |
| BuyLine | household, item or text, status (TO_BUY, ORDERED, DONE), who ordered it and when | One open line for each item; low items appear by themselves |

The [spec of Phase 1](specs/002-core-domain.md) has the details.

#### Planned for later

Phase 1 leaves these out, because they do not help a household to avoid running out. Its data model keeps room for them.

| Feature | What it adds |
|---|---|
| Expiry dates | Batches of an item, each with its own amount and date; "expires this week" |
| Amounts per place | An amount for each item and place, next to the total |
| Prices and spending | A price and a date for each purchase; spending and waste over time |
| Barcodes | Product details from Open Food Facts when adding an item |
| Measured amounts | A `Quantity` of amount and unit that converts between g and kg and between ml and l |

### AI data (Python, `ai`)

| Entity | Purpose |
|---|---|
| Conversation | Chat history, owned by one user |
| AgentRun | Graph, prompt and model versions, tokens, cost, status, tool calls |
| Approval | Proposed changes, decision, who decided and when, expiry |
| Digest | Proactive summary shown to a user |
| Feedback | Rating and comment on an answer |
| EvalResult | Scores per dataset version and commit |
| ProcessedEvent | Ids of events already handled |

### Events

Such as `MemberJoined`, `ItemUsed`, `ItemLow` and `OrderArrived`, and later `ItemExpiringSoon`. Each has a versioned JSON Schema. They are added in Phase 2, with their first reader.

## 5. AI agent

The agent acts for the signed-in user across every household they belong to. It reads within the user's permissions and proposes changes as a reviewable diff.

### Capabilities in the first release

| Capability | Example |
|---|---|
| Questions about one household | "Do we have pasta at the apartment?" |
| Questions across households | "What is running low across all my places?" |
| Changes in plain language | "I used 2 eggs and the last milk" |
| Shopping proposals | "We have guests on Saturday, what are we missing?" |
| Proactive digest | A short summary of what is low and what to buy |

### Flow

One graph: `classify_intent` → `gather_context` → `plan` → `propose_changes` → `await_approval` → `apply_changes` → `respond`. Plain questions go from `gather_context` straight to `respond`.

```mermaid
sequenceDiagram
    actor User
    participant BFF
    participant Agent as Python AI service
    participant Java as Java app

    User->>BFF: "I used the last milk"
    BFF->>Agent: message, token for the agent
    Agent->>Java: read tools, token for Java
    Java-->>Agent: households and stock
    Agent-->>User: proposed change, via the BFF
    Note over Agent: run paused, state saved in Postgres
    User->>BFF: approve
    BFF->>Agent: decision, fresh token
    Agent->>Java: write tools, approval id
    Java->>Java: check permissions, apply, audit
    Java-->>Agent: result
    Agent-->>User: confirmation, via the BFF
```

### Rules

- **Nothing is written before approval.** A proposal exists only in Python's `Approval` record. The user can approve, edit or reject it, and it expires if left unanswered.
- **Choosing the household.** The model may choose only from the user's own households. Java checks membership and role on every call. The approval card always names the household, and the agent asks when the choice is unclear.
- **Safe to retry.** Write tools take the approval id as an idempotency key, so a resumed or repeated run cannot apply a change twice.
- **Stale proposals.** If the stock changed after the proposal, Java rejects the write and the agent proposes again.
- **Tokens are never saved with the run.** A paused run continues with the token from the approval request, even hours later.
- **Digests have no tool access.** They start from an event, when no user is present, so they use only the data in the event. Acting on a suggestion starts a normal run with the user's token and approval.
- **Limits.** Daily token budget per user, maximum tool calls per turn, timeouts, and a fallback model.

### Evals

A golden set of about 50 conversations runs against a seeded household. It scores tool choice, correctness, approval discipline, refusal of other users' data, and resistance to prompt injection, for example through item names.

- **Every pull request:** a fast subset with recorded model responses. A score below the threshold fails the build.
- **Weekly and before each release:** the full set against the real model. A score below the threshold blocks the release.

Running the full set nightly would mean about 1,500 conversations a month, which would use up the LLM budget.

## 6. Dashboards

| Dashboard | Who sees it | Content |
|---|---|---|
| To buy | Every member | What is low, what to buy, what is on its way |
| Activity | Every member | Who used, bought or corrected what |
| All my households | The signed-in user | How many things each household has to buy |
| Spending and waste (later) | OWNER and ADMIN | Spend per month, most used items, items that expired unused |
| Agent operations | Platform admin | Runs, cost, p95 latency, tool errors, approval rate, eval trend |
| Platform health | Platform admin | SLOs, error rates, traces |

Agent operations and Platform health live in Grafana, with Keycloak sign-on. The others are part of the web app and read from Java.

## 7. Security and privacy

### Identity and roles

Login uses the OIDC authorization code flow with PKCE, with Google login available through Keycloak. Household roles live in the application database because they differ per household. Only the platform admin role lives in Keycloak.

| Role | Can do |
|---|---|
| VIEWER | Read |
| MEMBER | Also change items, amounts and the list of what to buy |
| ADMIN | Also invite people and change the household's settings |
| OWNER | Everything; a household always has at least one |

Java checks roles in its application layer, with tests for every role. The specs set the exact rules per operation.

### Tokens between services

Each service accepts only tokens issued for it.

1. The BFF exchanges the user's token for one aimed at Java or at Python.
2. Python exchanges its token for one aimed at Java before it calls tools.
3. Java reads the user from the token's subject and the calling application from its client id. The audit trail therefore records both the user and the agent.

This uses Keycloak's standard token exchange, which is on by default but must be switched on for each client that uses it. The caller must be in the audience of the token it exchanges, the exchange can only narrow the audiences already available, and the new token cannot outlive the old one. Keycloak's separate delegation feature is still a preview, so the design does not depend on it.

Application code uses no Keycloak-specific APIs. Token exchange support varies between providers, so check it before replacing Keycloak.

### Protection

- Rate limits, CSRF protection and a strict CORS policy at the BFF.
- No secrets in the repository. Cluster secrets are encrypted with SOPS or Sealed Secrets.
- Dependency, code, secret and image scanning in CI, plus an OWASP ZAP baseline scan.
- No inventory data or prompt text in logs.
- Users can export their data and delete their account. A privacy note names the LLM provider.

## 8. Observability and audit

One trace id links the user's click, the Java request, the agent run, each model and tool call, and the audit record.

- **Logs:** structured JSON with trace, user and household ids.
- **Traces and metrics:** OpenTelemetry in every service, with OpenInference spans for agent nodes and model calls.
- **Product metrics:** items added, lists confirmed, proposals approved, edited or rejected.
- **AI metrics:** tokens, cost, latency, tool calls, eval scores.
- **Starting SLOs:** 99.5% API availability, and p95 under 300 ms for reads, with burn-rate alerts.
- **Audit trail:** every change of an amount is recorded with who made it, the difference and the result. Users see it as household activity. Agent actions also record on whose behalf, the run and the approval.

Dashboards and alert rules are kept as code in the repository.

## 9. External integrations

| Integration | Purpose | If it fails |
|---|---|---|
| LLM provider | The agent | Fallback model, then a clear error; the rest of the app keeps working |
| Open Food Facts (later) | Product details by barcode | Cache and circuit breaker; the user types the details |
| Email (Mailpit locally) | Invitations, and later expiry reminders | Retry from the outbox |

## 10. Technology

Versions were checked on 2026-12-15. Pin the latest stable release when each part is created.

| Area | Choice |
|---|---|
| Java | Java 25, Spring Boot 4.x, Spring Modulith, Spring Security, Spring AI 2.x (MCP server only), Gradle with Kotlin DSL |
| Python | Python 3.13, FastAPI, Pydantic 2, SQLAlchemy 2 (async), LangGraph 1.x, langchain-mcp-adapters, uv |
| Web | TypeScript, React, Vite, TanStack Query, generated API client, pnpm |
| Data | PostgreSQL, Flyway (Java), Alembic (Python) |
| Identity | Keycloak |
| Resilience | Resilience4j |
| Java quality | JUnit 5, Testcontainers, ArchUnit, Spotless, Error Prone, NullAway |
| Python quality | pytest, Testcontainers, ruff, mypy |
| Web quality | ESLint, unit tests, Playwright end to end |
| Security checks | CodeQL, GitHub dependency review, Dependabot, gitleaks |
| Operations | Docker Compose locally; k3s, Traefik, Helm, Argo CD, cert-manager, CloudNativePG, Terraform |

## 11. Delivery and runtime

**Pull requests** run every check for every project, so a change in one that breaks another is found before the merge: build, format, static checks, tests, contract checks and security scans. Only the fast eval subset depends on what changed, because it calls paid models. End-to-end tests run on the full stack in Docker Compose.

**Main** builds images, creates SBOMs, signs the images and pushes them to GHCR. It then updates the image tags in `deploy/gitops`. Argo CD syncs the cluster, and smoke tests follow. Each merge also reports the Java libraries in use to GitHub, which warns about vulnerable ones.

**Runtime** is one VM with k3s. Terraform creates the VM, firewall, DNS and object storage. CloudNativePG runs Postgres with backups to object storage. A single VM means no high availability: an outage lasts until the VM is back or restored from backup.

**Cost** is capped at 50 USD a month. Estimates to confirm when ordering: VM (8–16 GB RAM) €9–17, backups about €5, domain about 1 USD, LLM 15–25 USD with a hard cap.

**Local development:** `just up` starts the whole stack with a demo user who has two households.

## 12. Repository layout

```text
homestock/
  README.md  CLAUDE.md  AGENTS.md
  justfile               # up, test, lint, eval
  .claude/               # project skills and hooks
  .github/workflows/
  bff/                   # Java: gateway, same Gradle build as backend
  backend/               # Java: modular monolith
  agent/                 # Python: AI service
  web/                   # React app
  contracts/             # OpenAPI, event and tool schemas
  evals/                 # golden datasets and thresholds
  deploy/                # compose, helm, gitops, terraform
  observability/         # dashboards and alert rules
  docs/
    high-level-design.md
    adr/  specs/  plans/  runbooks/
```

**Workflow for each feature:** spec in `docs/specs/`, plan in `docs/plans/`, tests first, small commits on a branch, CI, review, merge. Decisions with lasting impact become ADRs.

## 13. Roadmap

Each phase ends with a working system that passes its gate.

| Phase | Scope | Gate |
|---|---|---|
| 0. Foundation | Login through every layer, households, members and roles | A user signs in, creates a household and invites a member; CI is green |
| 1. Core domain | Items, places, amounts with their history, the list of what to buy; a first basic deployment | A household sees what is low, orders it once and gets it into the amount at home; the app is online with test data only |
| 2. AI service | Agent, MCP tools, events, approvals, evals | Eval threshold met; no write without approval; no access to other users' data |
| 3. Production | Google login, rate limits, Argo CD, backups, signed images, tracing, dashboards, alerts | A backup has been restored successfully; one trace runs from click to audit |
| 4. Launch | Digests, agent operations dashboard, cost limits, feedback into evals, data export and account deletion | Safe for real users and their data |
| Later, not yet placed | Expiry dates, amounts per place, prices and spending, barcodes, measured amounts | Decided when a phase takes one up |

### Phase 0 steps

A working slice comes first, so the riskiest part (login and tokens across services) is proven before features are built on it.

1. **Repository base:** layout, `justfile`, `AGENTS.md` and root `CLAUDE.md`, first hooks and skills, first ADRs, basic CI.
2. **Local stack:** `just up` starts Postgres with its three schemas and Keycloak with demo users.
3. **Login slice:** sign in through the BFF and show "who am I" from Java. This step also tests SSE streaming through the BFF, and the token exchange from BFF to Python to Java, with a minimal Python service.
4. **Households:** create and list, from contract to UI, with module boundary tests.
5. **Members and roles:** email invitations, and permission tests for every role.
6. **Finish:** end-to-end test, setup instructions, and a review of the skills and hooks added along the way.

## 14. Risks

| Risk | Response |
|---|---|
| SSE may not stream well through the Web MVC gateway; its documentation does not cover this | Test in Phase 0, step 3. Fallback: the reactive gateway with Redis sessions |
| Token exchange across three services is easy to misconfigure | Test in Phase 0, step 3, with automated checks that tokens for the wrong service are rejected |
| Everything must fit in the memory of one VM | Measure at the first deployment in Phase 1. Fallback: hosted Grafana or a larger VM |
| LLM costs grow with use | Hard monthly cap, per-user budgets, cheaper model for classification |

## 15. Open questions

| Question | Proposal | Decide by |
|---|---|---|
| May external AI clients, such as Claude Desktop, use the MCP server? They would bypass Homestock's approval step and need a public endpoint. | Read-only tools at first, with the user's own login | Phase 2 |
| Is pgvector needed? No feature in the first release uses it. | Leave it out until one does | Phase 2 |
| Grafana Cloud or self-hosted Grafana? | Decide after measuring memory on the VM | Phase 3 |
| A separate LLM tracing tool, such as Langfuse or LangSmith? | Start with Grafana only | Phase 2 |
