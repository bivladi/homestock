# Phase 0: foundation

Status: approved · 2026-12-16
Parent: [high-level design](../high-level-design.md)

## 1. What this phase delivers

A person can sign up, create a household, invite someone by email, and manage who has which role. Behind that, the phase proves the two riskiest technical points: tokens passed safely between three services, and streaming through the BFF.

**Gate:** in the automated end-to-end test, one user signs in, creates a household and invites a second user, who signs up and joins. CI is green.

### Not in this phase

- Items, stock, shopping lists, dashboards and the audit trail (Phase 1). Household changes made in Phase 0 are logged, not audited.
- Deleting a household (Phase 1)
- The agent, MCP tools and any LLM call (Phase 2)
- Google login, rate limits, tracing (Phase 3)
- Any deployment beyond the local machine and CI

## 2. Behaviour

### 2.1 Sign-in

- A signed-out visitor sees a landing page with one "Sign in" button, which opens Keycloak's login page. New users can register there and must verify their email address.
- After login the user returns to the page they came from.
- When the session has expired, API calls return 401 and the web app sends the user to sign in again.
- Signing out ends both the Homestock session and the Keycloak session.

### 2.2 Households

- Any signed-in user can create a household and becomes its OWNER.
- Name: 1 to 80 characters, not necessarily unique. Timezone: preset from the browser. Currency: ISO 4217 code, preset to EUR.
- The home page lists the user's households with their role in each. With none yet, it shows the create form.

### 2.3 Roles and permissions

| Action | VIEWER | MEMBER | ADMIN | OWNER |
|---|---|---|---|---|
| View the household and its members | ✓ | ✓ | ✓ | ✓ |
| Leave the household | ✓ | ✓ | ✓ | ✓ |
| Change name, timezone or currency | | | ✓ | ✓ |
| See, send and revoke invitations | | | ✓ | ✓ |
| Invite as MEMBER or VIEWER | | | ✓ | ✓ |
| Invite as ADMIN or OWNER | | | | ✓ |
| Change role or remove: MEMBER, VIEWER | | | ✓ | ✓ |
| Change role or remove: ADMIN, OWNER | | | | ✓ |

- An ADMIN can assign only MEMBER and VIEWER.
- Revoking an invitation needs the same right as sending one for that role.
- A household always keeps at least one OWNER. The last OWNER cannot leave, be removed or be given a lower role.
- A person who is not a member gets 404 for that household, so its existence is not revealed. A member without the right role gets 403.

MEMBER and VIEWER have the same rights in this phase. They differ once stock exists.

### 2.4 Invitations

1. An OWNER or ADMIN enters an email address and a role.
2. The person receives an email with a link that is valid for 7 days and works once.
3. The link opens a page showing the household name, the role and who sent the invitation. If needed, the person signs in or registers first and then returns to this page.
4. They accept and become a member.

| Case | Result |
|---|---|
| Signed in with a different email address than the invited one | Refused, with a message to sign in with the invited address |
| Link expired, revoked, already used or unknown | One common message: "This invitation is no longer valid" |
| The address already belongs to a member | Refused when sending |
| The address already has a pending invitation | The new invitation replaces the old one |
| The inviter has lost the right to invite | The invitation stays valid until revoked or expired |
| More than 20 pending invitations in a household | Refused when sending |
| The email server is down | The invitation is saved and the email is retried |

Email addresses are compared without regard to upper and lower case.

### 2.5 Screens

```text
Home                                  Household: Apartment
┌──────────────────────────────┐      ┌──────────────────────────────────┐
│ Homestock            Anna ▾  │      │ ← Apartment               Anna ▾ │
│                              │      │ Members                 [Invite] │
│ Your households       [New]  │      │  Anna    OWNER                   │
│  Apartment            OWNER  │      │  Ben     MEMBER ▾       [Remove] │
│  Office               VIEWER │      │ Pending invitations              │
│                              │      │  kim@…   VIEWER, 5 days [Revoke] │
└──────────────────────────────┘      │ Settings                         │
                                      │  Name · Timezone · Currency      │
Invitation                            │ [Leave household]                │
┌──────────────────────────────┐      └──────────────────────────────────┘
│ Anna invited you to          │
│ "Apartment" as MEMBER        │
│        [Accept]              │
└──────────────────────────────┘
```

The layout works from 360 px wide. Controls a user may not use are hidden, and the server still checks every action.

## 3. Technical design

### 3.1 Local setup

One address serves the whole app, as in production. Traefik runs in Docker Compose at `http://localhost:8080`:

| Path | Goes to |
|---|---|
| `/api/**`, `/oauth2/**`, `/login/**`, `/logout` | BFF |
| everything else | Web app |

Keycloak is at `http://localhost:8081` and Mailpit at `http://localhost:8025`. The Java app and the Python service have no public port.

Tokens always name the public Keycloak address as issuer. Services reach Keycloak's token and key endpoints over the internal network, so those addresses are configured separately from the issuer.

| Command | Does |
|---|---|
| `just setup` | Enable the git hooks and check that the required tools are installed |
| `just up` / `just down` | Start or stop the whole stack |
| `just infra` | Start only Postgres, Keycloak, Mailpit and Traefik, to run services from an IDE |
| `just test` / `just lint` | Run all tests or all checks |
| `just test-fast` | Run only the unit tests, without Docker |
| `just e2e` | Run the end-to-end tests |

### 3.2 Database

One Postgres instance holds the `homestock` database and a separate `keycloak` database. In `homestock`, the users `core_app`, `ai_app` and `bff_app` each own one schema and cannot read the others.

Tables in `core`:

| Table | Columns |
|---|---|
| `app_user` | id, issuer, subject, display name, email; unique (issuer, subject) |
| `household` | id, name, timezone, currency, version, created at |
| `membership` | household id, user id, role, joined at; primary key (household id, user id) |
| `invitation` | id, household id, email, role, token hash, status (PENDING, ACCEPTED, REVOKED), invited by, expires at |
| `event_publication` | Managed by Spring Modulith |

- Ids are UUIDv7.
- `app_user` gives each person an internal id, separate from the identity provider's id, so the provider can be replaced later. The row is created or refreshed from token claims when the user calls the API.
- Every membership change locks the household row first. Otherwise two OWNERs removing each other at the same moment could leave none.

The `bff` schema holds the Spring Session tables. The `ai` schema is created empty, with Alembic set up.

### 3.3 Tokens

Keycloak clients in the `homestock` realm:

| Client | Used by | Token exchange |
|---|---|---|
| `homestock-bff` | BFF: login with PKCE, confidential | On |
| `homestock-agent` | Python service, confidential | On |
| `homestock-core` | Java app, as an audience only | Off |

| Call | Required audience | Calling client |
|---|---|---|
| BFF to Java | `homestock-core` | `homestock-bff` |
| BFF to Python | `homestock-agent` | `homestock-bff` |
| Python to Java | `homestock-core` | `homestock-agent` |

- The token from login is accepted by neither Java nor Python. Audiences come from optional client scopes that the BFF and Python request during the exchange.
- Java and Python check signature, issuer, expiry, audience and calling client.
- Exchanged tokens live at most 5 minutes. The BFF caches them in the session and renews them when needed.
- The BFF keeps the user's tokens in the HTTP session, which is stored in Postgres. They survive a restart and disappear at sign-out.

### 3.4 BFF

- The session cookie is `HttpOnly`, `SameSite=Lax`, and `Secure` outside local development.
- State-changing requests need a CSRF token, sent from a cookie into a request header.
- Unauthenticated `/api/**` calls get 401, never a redirect.
- Paths are forwarded unchanged: `/api/agent/**` to Python, every other `/api/**` to Java.

### 3.5 API

| Method and path | Purpose |
|---|---|
| `GET /api/me` | Signed-in user: id, name, email, and the calling client |
| `GET`, `POST /api/households` | List own households, create one |
| `GET`, `PATCH /api/households/{id}` | Read or change details |
| `GET /api/households/{id}/members` | List members |
| `PATCH`, `DELETE /api/households/{id}/members/{userId}` | Change role, remove; deleting yourself means leaving |
| `GET`, `POST /api/households/{id}/invitations` | List pending, send |
| `DELETE /api/households/{id}/invitations/{invitationId}` | Revoke |
| `POST /api/invitations/preview` | Details for the invitation page; token in the body |
| `POST /api/invitations/accept` | Accept; token in the body |
| `GET /api/agent/whoami` | Python calls Java's `/api/me` for the user and returns the result |
| `GET /api/agent/stream-check` | Test stream, see 3.7 |

- `contracts/openapi.yaml` describes the Java API and generates the Java interfaces and the TypeScript client.
- Errors use Problem Details (RFC 9457) with a stable `code` field. Breaking a household rule, such as removing the last OWNER, returns 409.
- `PATCH` on a household carries its version. An outdated version returns 409.
- The two `/api/agent` endpoints exist only in the local and CI profiles and are replaced in Phase 2.

### 3.6 Invitation emails

Creating an invitation publishes an internal event in the same transaction. A listener then creates a random 256-bit token, stores only its SHA-256 hash, and sends the email. Failed deliveries are retried on a schedule, each time with a new token, so the token itself is never stored.

The link has the form `/invitation#token=…`. The part after `#` is not sent to servers, which keeps it out of access logs. The web app takes it out of the address and keeps it in the browser's local storage for up to a day, because confirming a new account often continues in another tab. Signing out removes it.

### 3.7 Streaming check

`stream-check` sends 20 numbered events, one every 500 ms. The check passes when, through Traefik and the BFF:

- the first event arrives within 1 second and the others arrive one by one, not in a batch;
- a 2-minute stream (a longer setting of the same endpoint) is not cut off;
- closing the browser tab ends the stream in Python within 5 seconds.

If this fails and configuration does not fix it, we stop and review the fallback from the high-level design: the reactive gateway with Redis sessions.

### 3.8 Code structure

- Java base package: `dev.homestock`. One Gradle build in the repository root covers `bff/` and `backend/`.
- The backend has one business module, `households`, next to `identity`. Both consist of `adapter`, `application` with its input and output ports, and `domain` ([ADR 6](../adr/0006-ports-and-adapters-in-the-java-app.md)). The domain uses no Spring or JPA types.
- Permission rules are plain domain code in one place, called from the application services.
- Gradle fetches Java 25 and uv fetches Python 3.13, so versions are the same on every machine.

### 3.9 Instructions, skills and hooks

The repository carries its own guidance for AI coding agents. Each mechanism has one job: instruction files hold facts and rules, skills hold procedures we repeat, hooks enforce rules that must not depend on an agent remembering them, and CI has the final say because local hooks can be bypassed.

**Instructions**

- `AGENTS.md` holds the shared rules: architecture, commands, conventions. The root `CLAUDE.md` imports it and adds only what is specific to Claude Code, so there is one copy of every rule.
- `CLAUDE.md` states that specs go to `docs/specs/` and plans to `docs/plans/`, because the superpowers plugin uses other folders by default.
- `CLAUDE.md` also requires `prepare-pr` to run before superpowers deletes its working folder for a plan.
- `bff/`, `backend/`, `agent/` and `web/` get their own file in the step that first gives them conventions worth writing down. No file is longer than 200 lines.

**Skills** (`.claude/skills/`)

| Skill | What it does | Added in |
|---|---|---|
| `prepare-pr` | Drafts a short pull request text from the template, and saves the decisions and review findings from the superpowers working folder in a local report. It does not push or open anything. | Step 1 |
| `write-adr` | Writes a numbered ADR: context, decision, alternatives, consequences | Step 1 |
| `add-endpoint` | Adds an endpoint in a fixed order: contract, permission tests, Java, web client, UI | End of step 4 |
| `add-migration` | Adds a Flyway or Alembic migration that is safe for existing data, with a test | End of step 5 |

The last two are written from work already done by hand in this phase. Each skill is tried on a real task before it is merged.

The pull request text is short: what changed, and what a reader should know, such as pitfalls and known gaps. Decisions made while building, review findings and test results stay in the local report. A decision with lasting impact gets an ADR.

**Hooks**

| Hook | Runs in | Effect | Added in |
|---|---|---|---|
| Format on edit | Claude Code, after an edit | Formats the edited Python or web file | Step 1 |
| Commit check | Git pre-commit | Refuses secrets and badly formatted files, including Java | Step 1 |
| Fast tests | Git pre-push | Refuses the push if lint or unit tests fail in a changed project | Step 1 |
| Protected files | Claude Code, before an edit | Refuses edits to generated code and to migrations already on `main` | Step 4 |

- Java is not formatted on every edit, because starting Gradle each time is slow.
- Tests run at push and not at commit, so a failing test can be committed before the code that makes it pass.
- CI repeats the secret scan, format checks and tests. It also fails when a migration already on `main` was changed, renamed or deleted, which covers edits made through a shell command.
- Generated code is git-ignored and rebuilt from `contracts/` in every build.
- Git hooks live in `.githooks/`. `just setup` enables them and reports any missing tools.

More skills and hooks are added only after the same work has been done by hand at least once, or to prevent a mistake that happened or a clear risk. The commit message says which.

### 3.10 Code and dependency checks

| Check | Looks at | Runs | Blocks a merge |
|---|---|---|---|
| NullAway | Our Java code: values that could be null | Every compile | Yes, as a compile error |
| CodeQL | Security flaws in Java, Python, TypeScript and CI files | Pull requests, `main`, weekly | Yes, for errors and for security findings rated high or critical |
| Dependency review | Libraries a pull request adds or changes: Python, web, GitHub Actions | Pull requests | Yes, from severity moderate |
| Dependabot alerts | All libraries, including those our Java libraries bring in | After a merge, and whenever a new vulnerability is published | No, it opens an alert |
| Dependabot updates | New versions that are at least 7 days old | Weekly | No, it opens pull requests |

Vulnerable Java libraries are reported only after the merge. GitHub cannot read them from Gradle files, so the build reports them. That needs write access to the repository, which code from a pull request must not have. When the vulnerable library comes with another one, such as Spring Boot, Dependabot only warns: the fix is a new version of that other library.

GitHub does not apply the CodeQL rule to the pull requests Dependabot opens.

## 4. Tests

| Level | Covers |
|---|---|
| Java unit | Every cell of the permission table, the last-OWNER rule, invitation states |
| Java architecture | Module and layer boundaries |
| Java integration (Testcontainers) | Repositories, migrations, API, two OWNERs leaving at once, email retry |
| Database | Each database user is refused access to the other schemas |
| Python | Token checks, `whoami` with a stubbed Java |
| Tokens, real Keycloak | Accepted on the right service; refused for wrong audience, wrong calling client, expired, or the raw login token |
| Hooks | A planted fake secret and a badly formatted file cannot be committed; a failing unit test stops a push; a migration on `main` cannot be edited, while a new one can |
| Web unit | Forms, controls hidden by role, expired session |
| End to end, HTTP (pytest) | API through the BFF, sign-in, tokens, streaming check, invitation email read from Mailpit |
| End to end, browser (Playwright) | The gate scenario; a VIEWER and a non-member are refused; sign-out; closing the tab ends a stream |

Permission, token and domain tests are written before the code they cover.

## 5. Steps

Each step ends in a working state and is reviewed before the next begins.

| Step | Delivers | Done when |
|---|---|---|
| 1. Repository base | Git, layout, `justfile`, `AGENTS.md` and root `CLAUDE.md`, empty but buildable projects, CI that checks every project, pull request template, format, commit and push hooks, skills `prepare-pr` and `write-adr`, ADRs 1–4 | `just lint` and `just test` pass locally and in CI; the hook tests pass; the pull request for this step was drafted with `prepare-pr` |
| 2. Local stack | Compose with Postgres, Keycloak realm import, Mailpit, Traefik; demo users Anna and Ben | `just infra` starts cleanly from nothing; the schema isolation test passes |
| 3. Login slice | BFF login, `/api/me`, `whoami` through Python, streaming check, landing page | Token tests and the streaming check pass; a user sees their own name |
| 4. Households | Create, list, view and edit, from contract to UI; protected-files hook and its CI check; skill `add-endpoint` | Boundary and hook tests pass; a household can be created in the browser |
| 5. Members and roles | Invitations, emails, member management; skill `add-migration` | Every permission test passes; at least one endpoint was added with `add-endpoint` |
| 6. Finish | Full end-to-end suite, README with setup instructions, review of instructions, skills and hooks to remove what was not useful | The gate is met |

**First ADRs:** (1) service split and monorepo, (2) BFF on Web MVC with server-side sessions, (3) outbox instead of a broker, (4) token exchange and internal user ids.

## 6. Decisions confirmed at approval

| Question | Decision | Applies from |
|---|---|---|
| Licence of the public repository | Apache 2.0 | Step 1 |
| Must the invited email address match the account that accepts? | Yes. A forwarded link then cannot give a stranger access, but people must use the invited address | Step 5 |
