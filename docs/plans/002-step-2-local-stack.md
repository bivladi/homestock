# Phase 0, step 2: Local stack Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** `just infra` starts Postgres, Keycloak, Mailpit and Traefik from nothing, ready for the login work in step 3.

**Architecture:** One Compose file describes the four services. Everything they need (database users, the Keycloak realm, routes) is read from files in `deploy/compose/`, so nobody sets anything up by hand. The tests start a second, separate copy of the stack on other ports and never touch the developer's data.

**Tech Stack:** Docker Compose, Postgres, Keycloak, Mailpit, Traefik; tests with pytest and the Python standard library.

**Spec:** [docs/specs/001-foundation.md](../specs/001-foundation.md), sections 3.1 to 3.3, 4 and step 2 of section 5

## Global Constraints

- Traefik is at `http://localhost:8080`, Keycloak at `http://localhost:8081`, Mailpit at `http://localhost:8025`.
- Tokens always name the public Keycloak address as issuer. Services reach Keycloak over the internal network.
- One Postgres instance holds the databases `homestock` and `keycloak`. In `homestock`, the users `core_app`, `ai_app` and `bff_app` each own one schema (`core`, `ai`, `bff`) and cannot read the others.
- Exchanged tokens live at most 5 minutes.
- Every published port is bound to `127.0.0.1`. Every image is pinned by version and digest.
- The passwords in the repository are only for this local stack. Each contains `local-only`, and none is used anywhere else.
- `just test-fast` still needs no running Docker. `just test` now does.
- Test names say what is checked. Commit messages follow Conventional Commits, without a `Co-Authored-By` line for an AI tool.
- Work happens on the branch `phase-0/step-2-local-stack`. Nothing is pushed before the Finish section.

**Pinned images** (checked 2026-12-17, all available for Intel and ARM):

| Image | Digest |
|---|---|
| `postgres:18.7-alpine` | `sha256:5a7b763f3942d5a6fb42d1d966db8b86de69dfb6ebe7a95670231bc110622a9d` |
| `quay.io/keycloak/keycloak:26.8.3` | `sha256:d4b6ba7b426d96b94d4b47d631d6eaa435c86a4857785491522aec92c51bc222` |
| `axllent/mailpit:v1.35.1` | `sha256:1f1a10999bb1ff72519f4d2693b1e08d878dd90f3beeb6abb5ecf1889f960721` |
| `traefik:v3.8.2` | `sha256:941d9c397e4e3a22376d0c7d188c441375f42ff6314330a67ab9ea5a21c32968` |
| `traefik/whoami:v1.12.0` (tests only) | `sha256:c4717a8d1f0134a7444e24f881160e033991f23027c6c5a9a3f8fd22e70d1d44` |

## Decisions in this plan

| Decision | Reason |
|---|---|
| `just up` comes in step 3. This step adds `just infra`, `just down` and `just infra-reset` | `just up` also runs our own services, and they do nothing useful before step 3 |
| `just infra-reset` is new, not in the spec | Postgres and Keycloak read their setup files only when they start empty. Without it, a changed realm file seems to have no effect |
| Local passwords are written in the Compose file and the realm file | No setup step, and they open nothing outside this computer. Deployed environments get their own in Phase 3 |
| Token exchange is already tried here, without our services | It depends on many realm settings. Finding a mistake now is cheaper than in the middle of step 3 |
| Traefik reads its routes from a file, not from Docker | It then needs no access to the Docker socket, which would give it control of the whole computer |

## Review Focus

1. **A second `just infra`** on a running or stopped stack: it succeeds and keeps the data. (Task 1)
2. **The database setup fails halfway.** The stack must not report that it is ready. (Task 1)
3. **The developer's stack is running during the tests.** The tests use their own project name, ports and data. (Task 1)
4. **A token requested over the internal address** still names the public issuer. (Task 2)
5. **Paths that only look similar**, such as `/apiary` or `/logout-help`, go to the web app. (Task 3)

## Before starting

Start Docker Desktop. The first start downloads about 1 GB of images.

## File structure

| Path | Responsibility |
|---|---|
| `deploy/compose/compose.yaml` | The four services |
| `deploy/compose/postgres/init.sh` | Databases, users and schemas |
| `deploy/compose/keycloak/homestock-realm.json` | Realm: clients, scopes, demo users, email server |
| `deploy/compose/traefik/routes.yaml` | Which path goes where |
| `deploy/tests/` | Tests for all of the above, with their own `pytest.ini` |
| `deploy/tests/compose.test.yaml` | Two echo services that stand in for the BFF and the web app |

## Ports

Each can be changed with the environment variable named here. The tests use this to run next to the normal stack.

| Service | Port | Variable | Port in tests |
|---|---|---|---|
| Traefik | 8080 | `HOMESTOCK_PORT` | 18080 |
| Keycloak | 8081 | `KEYCLOAK_PORT` | 18081 |
| Mailpit, web page | 8025 | `MAILPIT_PORT` | 18025 |
| Mailpit, SMTP | 1025 | `SMTP_PORT` | 11025 |
| Postgres | 5432 | `POSTGRES_PORT` | 15432 |

---

### Task 1: Postgres with separate schemas

**Files:**
- Create: `deploy/compose/compose.yaml`, `deploy/compose/postgres/init.sh`
- Modify: `justfile`, `scripts/changed_projects.py`, `tests/test_changed_projects.py`
- Test: `deploy/tests/pytest.ini`, `deploy/tests/conftest.py`, `deploy/tests/test_compose_file.py`, `deploy/tests/test_postgres.py`

**Interfaces:**
- Produces:
  - Recipes `infra`, `down`, `infra-reset`, `lint-stack`, `test-fast-stack`, `test-stack`, `format-stack`. `lint`, `test-fast`, `test` and `format` include them.
  - Project name `stack` at the end of `PROJECTS`.
  - Fixture `stack` (one per test run): starts the test copy and returns a `Stack` with `compose(*args: str, check: bool = True) -> subprocess.CompletedProcess`, and the addresses `app_url`, `keycloak_url`, `mailpit_url`.
  - Marker `docker` for every test that uses the fixture. `test-fast-stack` runs `-m "not docker"`.

- [ ] **Step 1: Add the new project to change detection, test first**

In `test_changed_projects.py`, add `"stack"` to `ALL` and to the expected `--format github` output (`stack=false`), and these cases:

```python
(["deploy/compose/compose.yaml"], ["stack"]),
(["deploy/tests/test_postgres.py"], ["stack"]),
(["agent/uv.lock"], ["agent", "tooling", "stack"]),       # replaces the existing case
(["agent/pyproject.toml"], ["agent", "tooling", "stack"]),  # replaces the existing case
```

The Python tests in `deploy/` are checked with the linter from `agent/`, which is why its version matters here.

Run: `just test-fast-tooling`
Expected: FAIL in the changed cases. Add the rules, run again, expected: PASS.

- [ ] **Step 2: Write the failing tests**

`test_compose_file.py`, without Docker running. It reads both Compose files as YAML:

- `test_images_are_pinned`: every image matches `name:version@sha256:<64 hex characters>`.
- `test_ports_are_only_open_on_this_computer`: every published port starts with `127.0.0.1:`.

`test_postgres.py`, marked `docker`. It runs `psql` in the container with `-h postgres` and a password. Without `-h`, Postgres accepts local connections without any password and the tests would prove nothing.

| Test | Checks |
|---|---|
| `test_user_can_use_own_schema` | Each of the three users creates a table, writes and reads a row, without naming the schema |
| `test_user_cannot_read_another_schema` | All six combinations fail with `permission denied for schema` |
| `test_user_cannot_create_in_public` | `permission denied for schema public` |
| `test_databases_are_separate` | `core_app`, `ai_app` and `bff_app` cannot connect to `keycloak`; `keycloak` cannot connect to `homestock` |
| `test_wrong_password_is_refused` | `password authentication failed` |
| `test_second_start_keeps_data` | A row is still there after `down` and `up --wait` |
| `test_not_ready_after_a_failed_setup` | With a setup script that stops before the last user, in its own project `homestock-test-broken`, `up --wait postgres` fails |

The fixture uses the project name `homestock-test` and the test ports. It removes containers and data of that project before and after the run, prints the container logs if the start fails, and adds `compose.test.yaml` once Task 3 creates it.

Run: `just test-stack`
Expected: FAIL, the Compose file does not exist.

- [ ] **Step 3: Write the Compose file and setup script**

- Project name `homestock`. Volume `postgres-data` at `/var/lib/postgresql`: since version 18 the image no longer uses `/var/lib/postgresql/data`.
- `init.sh` stops at the first error. For `core_app`, `ai_app` and `bff_app`, in this order: create the user, its schema owned by it, and set its `search_path` to that schema. It removes the default `CONNECT` right of `PUBLIC` on both databases and grants it only to the users that need it. The user and database `keycloak` are created before these three.
- The health check connects over TCP as `bff_app`, the last user created. During setup Postgres does not listen on TCP, so the check cannot pass too early or after a failed setup.

- [ ] **Step 4: Add the recipes**

| Recipe | Runs |
|---|---|
| `infra` | `docker compose … up --detach --wait`, then prints the three addresses |
| `down` | `docker compose … down` |
| `infra-reset` | `docker compose … down --volumes`, marked `[confirm]` because it deletes all local data |
| `lint-stack` | `docker compose … config --quiet`, then ruff for `deploy/tests` |
| `test-fast-stack`, `test-stack` | pytest without or with the Docker tests |

- [ ] **Step 5: Run `just lint-stack test-stack`, then `just infra` twice, then `just down`.** Expected: PASS, and exit code 0 each time.

- [ ] **Step 6: Commit** `build: add local postgres with one schema per service`

---

### Task 2: Keycloak and Mailpit

**Files:**
- Create: `deploy/compose/keycloak/homestock-realm.json`
- Modify: `deploy/compose/compose.yaml`
- Test: `deploy/tests/oidc.py`, `deploy/tests/test_keycloak.py`

**Interfaces:**
- Consumes: the `stack` fixture
- Produces, used by step 3:
  - Realm `homestock`, clients `homestock-bff`, `homestock-agent` and `homestock-core`
  - Optional client scopes `homestock-core-access` and `homestock-agent-access`, which add that audience to a token
  - Client secrets `homestock-bff-local-only` and `homestock-agent-local-only`
  - Users `anna@example.com` and `ben@example.com`, password `homestock-local-only`
  - Internal Keycloak address `http://keycloak:8080`
  - Test helpers `sign_in(stack, email, password) -> Tokens`, `exchange(stack, client, token, audience) -> dict` and `claims(token) -> dict`

- [ ] **Step 1: Write the failing tests** (all marked `docker`)

`sign_in` follows the real login form with the authorization code flow and PKCE, using `urllib` and a cookie jar. It reads the code from the redirect and does not follow it, because the BFF does not exist yet.

| Test | Checks |
|---|---|
| `test_issuer_is_public_on_both_addresses` | Discovery over `localhost` and over `http://keycloak:8080` gives the same public `issuer`; the second one gives an internal `token_endpoint` |
| `test_demo_users_can_sign_in` | Anna and Ben: the ID token has `sub`, `email`, `email_verified: true` and `name` |
| `test_login_token_is_not_meant_for_services` | `aud` contains neither `homestock-core` nor `homestock-agent` |
| `test_bff_exchanges_token_for_each_service` | For both services: `aud` is exactly that service, `azp` is `homestock-bff`, `sub` is unchanged, lifetime at most 300 seconds |
| `test_agent_exchanges_token_for_core` | Starting from the BFF's token for `homestock-agent`: `aud` is `homestock-core`, `azp` is `homestock-agent` |
| `test_agent_cannot_exchange_token_meant_for_core` | Refused: the agent is not in the token's audience |
| `test_login_without_pkce_is_refused` | The redirect carries `error=invalid_request` |
| `test_password_grant_is_refused` | `unauthorized_client` |
| `test_registration_sends_verification_email` | After filling in the registration form, Mailpit's API shows one email to that address containing a link to the public Keycloak address |

Run: `just test-stack`. Expected: FAIL, no such service `keycloak`.

- [ ] **Step 2: Add both services**

Keycloak: `start-dev --import-realm`, database `keycloak`, starts when Postgres is healthy.

| Setting | Value |
|---|---|
| `KC_HOSTNAME` | `http://localhost:${KEYCLOAK_PORT:-8081}` |
| `KC_HOSTNAME_BACKCHANNEL_DYNAMIC` | `true`, so internal callers get internal addresses |
| `KC_HEALTH_ENABLED` | `true` |
| `KC_BOOTSTRAP_ADMIN_USERNAME`, `KC_BOOTSTRAP_ADMIN_PASSWORD` | `admin`, `homestock-local-only` |

The image has no curl, so the health check uses the Bash command from Keycloak's documentation against `/health/ready` on port 9000. Mailpit uses the check built into its image.

- [ ] **Step 3: Write the realm file**

- Realm: registration on, email as username, email verification on, password reset on, access tokens live 300 seconds, email server `mailpit:1025`, sender `homestock@example.com`.
- `homestock-bff`: confidential, only the standard flow, PKCE `S256` required, attribute `standard.token.exchange.enabled`. Redirect address `${HOMESTOCK_URL}/login/oauth2/code/homestock`, and after logout `${HOMESTOCK_URL}/`. Optional scopes: both access scopes.
- `homestock-agent`: confidential, no login flows, token exchange on. Optional scope: `homestock-core-access`.
- `homestock-core`: no flows and no token exchange.
- `fullScopeAllowed` is off for all three, so tokens carry no unrelated roles or audiences.
- The two access scopes each hold one `oidc-audience-mapper`.
- Demo users have first and last name and a verified email. Otherwise Keycloak interrupts their first login.

Keycloak fills in `${HOMESTOCK_URL}` from the environment, which Compose sets from `HOMESTOCK_PORT`. A realm file that lists its own scopes does not get the built-in ones, so `basic` (it carries `sub`), `profile` and `email` are written out as well.

- [ ] **Step 4: Run `just test-stack`.** Expected: PASS.

- [ ] **Step 5: Commit** `build: add keycloak realm with demo users and mailpit`

---

### Task 3: Traefik

**Files:**
- Create: `deploy/compose/traefik/routes.yaml`, `deploy/tests/compose.test.yaml`
- Modify: `deploy/compose/compose.yaml`, `deploy/tests/conftest.py`
- Test: `deploy/tests/test_routing.py`

**Interfaces:**
- Consumes: the `stack` fixture
- Produces: variables `BFF_URL` (default `http://host.docker.internal:8083`) and `WEB_URL` (default `http://host.docker.internal:5173`). Step 3 uses the defaults for services started from an IDE and sets both in `just up`.

- [ ] **Step 1: Write the failing tests**

`compose.test.yaml` adds the echo services `bff` and `web` and points the two variables at them.

```python
@pytest.mark.parametrize(
    ("path", "service"),
    [
        ("/api/me", "bff"),
        ("/api/agent/whoami?x=1", "bff"),
        ("/oauth2/authorization/homestock", "bff"),
        ("/login/oauth2/code/homestock", "bff"),
        ("/logout", "bff"),
        ("/", "web"),
        ("/households/1", "web"),
        ("/apiary", "web"),
        ("/logout-help", "web"),
    ],
)
def test_path_goes_to(stack: Stack, path: str, service: str) -> None: ...
```

It also checks that the path and query arrive unchanged. Two more tests:

- `test_forwards_the_public_address`: the BFF sees `Host: localhost:18080`, which it needs to build correct login redirects.
- `test_unavailable_service_gives_502`: with the `bff` echo service stopped, `/api/me` returns 502 and `/` still works.

Run: `just test-stack`. Expected: FAIL, nothing listens on 18080.

- [ ] **Step 2: Add Traefik**

Routes: `/api/`, `/oauth2/` and `/login/` as prefixes and `/logout` as an exact path go to `BFF_URL`. Everything else goes to `WEB_URL`. Traefik fills in both with `{{ env "BFF_URL" }}`. The dashboard is off, the health check is `traefik healthcheck --ping`, and `host.docker.internal:host-gateway` makes the default addresses work on Linux too.

- [ ] **Step 3: Run `just test-stack`.** Expected: PASS.

- [ ] **Step 4: Commit** `build: route one local address to bff and web app`

---

### Task 4: CI and instructions

**Files:**
- Modify: `.github/workflows/ci.yml`, `README.md`, `AGENTS.md`

**Interfaces:**
- Consumes: output `stack` of `changed_projects.py`, recipes `lint-stack` and `test-stack`

- [ ] **Step 1: Make `ci` wait for a job `stack`.** Add the job name only to the `jobs` map first.

Run: `just test-fast-tooling`
Expected: FAIL in `test_final_job_waits_for_all_others`.

- [ ] **Step 2: Finish the job.** Same form as `tooling`: checkout, uv, just, `just lint-stack test-stack`, 15 minutes at most. Add `stack` to the outputs of `changes` and to `needs` of `ci`. GitHub's Ubuntu runner already has Docker and Compose.

- [ ] **Step 3: Update the instructions**

- `README.md`: a section "Run the local stack" with the three addresses, the demo users, the new commands, and when to use `just infra-reset`: after a change to the realm file or `init.sh`.
- `AGENTS.md`: the folder `deploy/`, the new commands, `-stack` as a suffix, and that `just test` needs Docker.

- [ ] **Step 4: Run everything from nothing**

With the normal stack running, run `just lint test`. Then, in a fresh clone, run `just infra-reset`, `just infra` and `just test`.
Expected: exit code 0, and the normal stack still runs after the tests. `infra-reset` deletes local data, so run it only while the stack holds nothing but demo data.

- [ ] **Step 5: Look at it by hand.** Open `http://localhost:8081/admin` and sign in as `admin`. Expected: the realm `homestock` with Anna and Ben. Open `http://localhost:8025`. Expected: an empty inbox.

- [ ] **Step 6: Commit** `ci: test the local stack`

---

## Finish

- [ ] Final review of the whole branch, then one round of fixes.
- [ ] Run `prepare-pr`.
- [ ] With the owner's go-ahead: push the branch and open the pull request. Expected: the job `ci` passes.
- [ ] The owner reviews and merges.

**Done when:** `just infra` starts cleanly from nothing, and the schema isolation tests pass locally and in CI.
