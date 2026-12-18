# Step 3: Login slice Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A person signs in through the BFF and sees their own name, which Java reads from a token meant only for Java. Python reaches Java the same way, and answers stream to the browser without delay.

**Architecture:** The BFF signs the user in with Keycloak and keeps the tokens in a session stored in Postgres. For each call it exchanges the login token for one aimed at Java or Python. Java and Python accept only tokens meant for them, from the clients allowed to call them. All services run together in Docker Compose for `just up` and for a new end-to-end suite.

**Tech Stack:** Spring Cloud Gateway Server Web MVC, Spring Security OAuth2 client and resource server, Spring Session JDBC, Flyway, Testcontainers; FastAPI with PyJWT; React; pytest for the end-to-end suite.

**Spec:** [docs/specs/001-foundation.md](../specs/001-foundation.md): sections 2.1, 3.1 to 3.5, 3.7, 4 and step 3 of section 5. [ADR 2](../adr/0002-bff-on-web-mvc.md) and [ADR 4](../adr/0004-token-exchange-and-internal-user-ids.md).

## Global Constraints

- Branch `phase-0/step-3-login`, from `main` after the code checks were merged.
- Tokens never reach the browser. The browser calls only the BFF, through Traefik at one address.
- Java and Python check signature, issuer, expiry, audience and calling client. Clock tolerance: 10 seconds.
- Java accepts tokens with audience `homestock-core` from the calling clients `homestock-bff` and `homestock-agent`. Python accepts audience `homestock-agent` from `homestock-bff` only.
- The login request asks only for `openid profile email`, never for an `*-access` scope.
- Tokens name the public Keycloak address as issuer. Services fetch keys and tokens from Keycloak's internal address, configured separately (spec 3.1).
- Session cookie: `HttpOnly`, `SameSite=Lax`, `Secure` outside the `local` profile. CSRF token in a cookie, sent back in the `X-XSRF-TOKEN` header.
- `GET /api/agent/whoami` and `GET /api/agent/stream-check` exist only when `HOMESTOCK_PROFILE` is `local` or `ci`.
- No token, cookie or personal data in logs. No change to the realm file, so nobody has to reset local data.
- Write the test first and see it fail. Commit messages follow Conventional Commits, without a `Co-Authored-By` line.

**Ports:** BFF 8083 and web 5173 when run from an IDE (Traefik's defaults), Java 8082, Python 8084. Inside Compose the web image listens on 8080.

**Pinned versions** (checked 2026-12-18): Spring Cloud `2026.0.0` (the release Spring Initializr pairs with Boot 4.2.0), PyJWT `2.15.1` with the `crypto` extra. Base images are pinned by version and digest, as in `compose.yaml`: `eclipse-temurin:25-jre`, `python:3.13-slim` with `ghcr.io/astral-sh/uv` at the version in `ci.yml`, `nginxinc/nginx-unprivileged` (stable). Look up the digests when writing the Dockerfiles.

## Already proven

- **Streaming works through the gateway.** A bare Spring Cloud Gateway Web MVC (Boot 4.2.0, Cloud 2026.0.0, default settings, virtual threads) behind Traefik passed every condition of spec 3.7 on 2026-12-18. The first event arrived after 0.01 seconds, 20 events came 0.5 seconds apart, and a 2-minute stream was not cut off. When the client disconnected, Python's generator was cancelled after 4 seconds, with events every second. That is within the spec's limit of 5, but close to it. The prototype had no login or session, so Task 6 checks again with them.
- Keycloak already does its part, as the stack tests show: PKCE is enforced, the exchanges give the right audiences, and the agent cannot exchange a token meant for Java.

## Decisions in this plan

| Decision | Reason |
|---|---|
| A new end-to-end suite in `e2e/`, in Python with pytest | The checks with real Keycloak, the sign-in and the streaming check need every service running together. The stack tests in `deploy/tests` keep their stand-in services. Browser tests with Playwright join this suite in step 6 |
| Services run in containers built from jars and files built on the computer | Gradle, pnpm and uv already cache their work there. Building inside Docker would repeat all of it |
| The BFF builds its Keycloak registrations in code, not from `issuer-uri` | Spring would fetch the discovery document from the public address, which a container cannot reach |
| The BFF creates the session tables with Flyway | Spring Session's own setup cannot run twice, and this records the tables like every other schema change |
| `app_user` ids come from Postgres 18's `uuidv7()` | No library needed |
| `POST /logout` answers `202` with Keycloak's sign-out address in `Location`, and the web app goes there | A page that sends a request in the background cannot follow a redirect to another site, and logging out by `GET` would allow forged logouts |
| The web app passes the page to return to as `returnTo`. The BFF accepts only a path on its own site | Keeps "return to the page they came from" without allowing a redirect to another site |
| The API contract (`contracts/openapi.yaml`) starts in step 4 | Step 4 brings the contract, the generated code and the `add-endpoint` skill together. `/api/me` moves into it then |
| The expiry and refresh tests shorten the token lifetime of the test stack through Keycloak's admin API | A real 5-minute token would make the suite slow. The realm file stays as it is |

## Review Focus

1. **A session older than the token lifetime.** After the login token and the exchanged tokens expire, the next call still works: the BFF refreshes and exchanges again. (Task 6, `test_session_outlives_its_tokens`)
2. **`returnTo` pointing to another site**, such as `//evil.example`, `https://evil.example` or `/\evil.example`, sends the user to `/`. (Task 3)
3. **What the BFF forwards.** The session cookie, the CSRF header and any `Authorization` header from the browser never reach Java or Python. (Task 3)
4. **The Keycloak session ended elsewhere**, for example by an administrator. Once the cached tokens run out, calls get 401, not 500. (Task 6)
5. **The test endpoints outside `local` and `ci`** answer 404. (Task 2)

---

### Task 1: Java: token checks and `/api/me`

**Files:**
- Modify: `gradle/libs.versions.toml`, `backend/build.gradle.kts`, `build-logic/src/main/kotlin/homestock.java-conventions.gradle.kts`, `justfile`
- Create in `backend/src/main/java/dev/homestock/identity/`: `api/MeController.java`, `application/CurrentUserService.java`, `domain/AppUser.java`, `infrastructure/JdbcAppUserRepository.java`; and `dev/homestock/security/SecurityConfiguration.java`
- Create: `backend/src/main/resources/application.yaml`, `backend/src/main/resources/db/migration/V1__app_user.sql`
- Test: `backend/src/test/java/dev/homestock/security/TokenCheckTest.java`, `backend/src/integrationTest/java/dev/homestock/identity/MeApiIntegrationTest.java`

**Interfaces:**
- Produces: `GET /api/me` → `200 {"id": "<uuid>", "name": "…", "email": "…", "client": "<azp>"}`; `401` without a valid token. Settings `HOMESTOCK_ISSUER`, `HOMESTOCK_KEYCLOAK_URL` (internal realm address), `HOMESTOCK_DB_URL`. Port 8082. Gradle test suite `integrationTest`, run by `just test-java` but not by `just test-fast-java`.

- [ ] **Step 1: Add the `integrationTest` suite** to the Java conventions, so every project can have tests that need Docker. `just test-java` runs `./gradlew test integrationTest`.
- [ ] **Step 2: Write `TokenCheckTest`** with tokens signed by a key made in the test, checked by the same decoder the app uses. A token is accepted with audience `homestock-core` from `homestock-bff`, and from `homestock-agent`. It is refused with: another audience; calling client `homestock-web`; no `azp`; another issuer; expired 11 seconds ago; signed by another key.
- [ ] **Step 3: Run it.** Expected: FAIL, the decoder does not exist.
- [ ] **Step 4: Write `SecurityConfiguration`**: a stateless resource server whose `JwtDecoder` fetches keys from `${HOMESTOCK_KEYCLOAK_URL}/protocol/openid-connect/certs` and checks issuer, a 10-second clock tolerance, the audience and the allowed calling clients. Everything except `/actuator/health/**` needs a token.
- [ ] **Step 5: Run it.** Expected: PASS.
- [ ] **Step 6: Write `MeApiIntegrationTest`**, using Testcontainers with the Postgres image of `compose.yaml` and its `init.sh`, signed in as `core_app`. It covers: the first call creates the user and returns name, email, id and client; a second call with a changed name returns the same id and the new name; without a `name` claim the email is used as the name; without a token the answer is 401 with no body that shows a stack trace.
- [ ] **Step 7: Run it.** Expected: FAIL.
- [ ] **Step 8: Write the migration, `AppUser`, the repository and the controller.** `app_user` as in spec 3.2, id `uuid default uuidv7()`. The repository inserts or updates in one statement on `(issuer, subject)` and returns the row. `AppUser` uses no Spring type.
- [ ] **Step 9: Run `just lint-java test-java`.** Expected: PASS.
- [ ] **Step 10: Commit** `feat(backend): accept tokens meant for java and return the signed-in user`.

### Task 2: Python: token checks, `whoami` and the streaming check

**Files:**
- Modify: `agent/pyproject.toml`, `agent/src/homestock_agent/app.py`
- Create in `agent/src/homestock_agent/`: `settings.py`, `tokens.py`, `core_client.py`, `dev_endpoints.py`
- Test: `agent/tests/unit/test_tokens.py`, `agent/tests/unit/test_whoami.py`, `agent/tests/unit/test_stream_check.py`

**Interfaces:**
- Consumes: Java's `GET /api/me` from Task 1.
- Produces: `create_app(settings: Settings | None = None) -> FastAPI`. `GET /api/agent/whoami` returns Java's answer unchanged. `GET /api/agent/stream-check?count=20&interval=0.5` sends `text/event-stream` events `id: <n>`, `event: tick`, `data: <n>`; `count` 1 to 600, `interval` 0.1 to 2.0 seconds, otherwise 422. When a client disconnects, it logs `stream-check cancelled after <n> events`. Settings from the environment: `HOMESTOCK_ISSUER`, `HOMESTOCK_KEYCLOAK_URL`, `HOMESTOCK_AGENT_CLIENT_SECRET`, `HOMESTOCK_CORE_URL`, `HOMESTOCK_PROFILE`. Port 8084.

- [ ] **Step 1: Move `httpx2` to the runtime dependencies and add `pyjwt[crypto]==2.15.1`.**
- [ ] **Step 2: Write `test_tokens.py`**, with keys made in the test: the same accepted and refused tokens as in Task 1 step 2, here with audience `homestock-agent`. The only allowed calling client is `homestock-bff`, so a token from `homestock-agent` is refused too.
- [ ] **Step 3: Write `test_whoami.py`**, with a stubbed Keycloak and a stubbed Java through `httpx2`'s mock transport. It exchanges the incoming token as `homestock-agent` with scope `homestock-core-access` and audience `homestock-core`, calls `/api/me` with the new token and returns its answer. A refused exchange gives 502, and so does Java being down, without the token in the message.
- [ ] **Step 4: Write `test_stream_check.py`**: 3 events with interval 0.1 arrive in order with their ids; `count=0` and `interval=5` give 422; with `HOMESTOCK_PROFILE=production` both test endpoints answer 404; without a token they answer 401.
- [ ] **Step 5: Run `just test-fast-agent`.** Expected: FAIL.
- [ ] **Step 6: Write the four modules.** Keys come from `${HOMESTOCK_KEYCLOAK_URL}/protocol/openid-connect/certs`, cached by PyJWT's key client. `dev_endpoints.py` holds both test endpoints and is registered only for `local` and `ci`.
- [ ] **Step 7: Run `just lint-agent test-agent`.** Expected: PASS.
- [ ] **Step 8: Commit** `feat(agent): accept tokens meant for the agent and call java for the user`.

### Task 3: BFF: sign-in, session, CSRF and routes

**Files:**
- Modify: `gradle/libs.versions.toml`, `bff/build.gradle.kts`
- Create in `bff/src/main/java/dev/homestock/bff/`: `KeycloakRegistrations.java`, `SecurityConfiguration.java`, `ReturnToPage.java`, `ServiceRoutes.java`, `ExchangedTokens.java`
- Create: `bff/src/main/resources/application.yaml`, `application-local.yaml`, `db/migration/V1__spring_session.sql`
- Test in `bff/src/test/java/dev/homestock/bff/`: `SignInTest.java`, `CsrfAndSessionCookieTest.java`, `ReturnToPageTest.java`, `ServiceRoutesTest.java`, `SignOutTest.java`; `bff/src/integrationTest/java/dev/homestock/bff/SessionStoreIntegrationTest.java`

**Interfaces:**
- Produces: `/oauth2/authorization/homestock?returnTo=<path>` starts the sign-in; the callback is `/login/oauth2/code/homestock`, as in the realm. `POST /logout` → `202` with `Location`. `/api/agent/**` goes to `HOMESTOCK_AGENT_URL`, every other `/api/**` to `HOMESTOCK_CORE_URL`, with the path unchanged. Settings `HOMESTOCK_ISSUER` (public), `HOMESTOCK_KEYCLOAK_URL` (internal), `HOMESTOCK_BFF_CLIENT_SECRET`, `HOMESTOCK_DB_URL`. Port 8083.

- [ ] **Step 1: Add Spring Cloud's BOM `2026.0.0` and the starters** for the gateway, OAuth2 client, Spring Session JDBC, Flyway and Postgres.
- [ ] **Step 2: Write `SignInTest`**: `/oauth2/authorization/homestock` redirects to the public Keycloak address with `code_challenge_method=S256` and `scope=openid profile email`. `GET /api/me` without a session gives 401, not a redirect, for both JSON and HTML `Accept` headers.
- [ ] **Step 3: Write `ReturnToPageTest`**: after sign-in, `returnTo=/households/1?tab=members` leads there. `//evil.example`, `https://evil.example`, `/\evil.example`, an empty value and no value lead to `/`.
- [ ] **Step 4: Write `CsrfAndSessionCookieTest`**: a `GET` sets the `XSRF-TOKEN` cookie, readable by scripts. A `POST` without the header gives 403, with the header it passes. The session cookie is `HttpOnly` and `SameSite=Lax`, and `Secure` except with the `local` profile.
- [ ] **Step 5: Write `ServiceRoutesTest`** with fake exchanged tokens: `/api/me` goes to Java with `Authorization: Bearer <token for homestock-core>`, and `/api/agent/whoami` goes to Python with the token for `homestock-agent`. The browser's `Cookie`, `X-XSRF-TOKEN` and `Authorization` headers are not forwarded. When the refresh or the exchange fails, the answer is 401 and the session ends.
- [ ] **Step 6: Write `SignOutTest`**: `POST /logout` with the CSRF header answers 202. `Location` is Keycloak's public sign-out address with `id_token_hint` and `post_logout_redirect_uri=<public address>/`, and the session is gone.
- [ ] **Step 7: Run them.** Expected: FAIL.
- [ ] **Step 8: Write the BFF.**
  - `KeycloakRegistrations`: three registrations. `homestock` uses the authorization code grant with PKCE. `homestock-core` and `homestock-agent` use token exchange with scopes `homestock-core-access` and `homestock-agent-access`. The browser-facing addresses (authorization, sign-out) use the public issuer, the others the internal address.
  - `ExchangedTokens`: an authorized client manager with the authorization code, refresh and token exchange providers. The exchange takes the `homestock` login token as subject, which is refreshed first when needed. The tokens are kept in the session.
  - `ServiceRoutes`: the two routes and the header rules above. Requests to `/api/**` never get a redirect.
  - `server.forward-headers-strategy: framework`, so the BFF builds its addresses from Traefik's forwarded headers.
  - Session tables: a copy of Spring Session's `schema-postgresql.sql`, with `spring.session.jdbc.initialize-schema: never`.
- [ ] **Step 9: Write `SessionStoreIntegrationTest`**: with Testcontainers Postgres signed in as `bff_app`, a session survives a restart of the application context.
- [ ] **Step 10: Run `just lint-java test-java`.** Expected: PASS.
- [ ] **Step 11: Commit** `feat(bff): sign in with keycloak and forward calls with exchanged tokens`.

### Task 4: Web: landing page, own name, sign-out

**Files:**
- Create: `web/src/api.ts`, `web/src/api.test.ts`
- Modify: `web/src/App.tsx`, `web/src/App.test.tsx`, `web/vite.config.ts`

**Interfaces:**
- Consumes: `GET /api/me`, `/oauth2/authorization/homestock?returnTo=`, `POST /logout` from Task 3.
- Produces: `getMe(): Promise<Me | null>` (`null` on 401), `signInUrl(returnTo: string): string`, `signOut(): Promise<void>`, `apiFetch(path: string, init?: RequestInit): Promise<Response>`. `type Me = { id: string; name: string; email: string; client: string }`.

- [ ] **Step 1: Write the tests.** `App.test.tsx`: when `/api/me` answers 401, the page shows a "Sign in" link to `/oauth2/authorization/homestock?returnTo=%2F`. When it answers 200, it shows "Signed in as Anna Adams" and a "Sign out" button. A 500 shows "Something went wrong. Try again later." and no "Sign in" link. `api.test.ts`: `signOut` sends `POST /logout` with `X-XSRF-TOKEN` from the cookie, and then goes to the `Location` it gets back. When `apiFetch` gets 401, it sends the browser to sign in, with the current path and query as `returnTo`.
- [ ] **Step 2: Run `just test-fast-web`.** Expected: FAIL.
- [ ] **Step 3: Write `api.ts` and the page.** All requests are same-origin. The Vite dev server accepts requests forwarded by Traefik as `localhost:8080`.
- [ ] **Step 4: Run `just lint-web test-web`.** Expected: PASS.
- [ ] **Step 5: Commit** `feat(web): show the landing page or the signed-in user`.

### Task 5: Containers and `just up`

**Files:**
- Create: `backend/Dockerfile`, `bff/Dockerfile`, `agent/Dockerfile`, `web/Dockerfile`, `web/nginx.conf`
- Modify: `deploy/compose/compose.yaml`, `justfile`, `.github/dependabot.yml`, `AGENTS.md`
- Test: `deploy/tests/test_compose_file.py`, `tests/test_dependabot.py`

**Interfaces:**
- Produces: Compose services `backend`, `bff`, `agent` and `web` in the profile `app`, each with a health check. `just up` builds the jars and the web files, then starts everything and waits until it is ready. `just down` stops the services too.

- [ ] **Step 1: Write the tests**: in `test_compose_file.py`, the four services are in the profile `app`, have health checks, and publish no port. Only `bff` has the BFF client secret and only `agent` the agent's. Their images run as a user other than root. `test_dependabot.py` already fails for a Dockerfile in a folder that Dependabot does not watch.
- [ ] **Step 2: Run `just test-fast-stack test-fast-tooling`.** Expected: FAIL.
- [ ] **Step 3: Write the Dockerfiles and services.** Java images copy the jar from `build/libs`. The agent image installs from `uv.lock` without the development tools. The web image serves `web/dist` with nginx, and answers every unknown path with `index.html`. `just up` sets Traefik's `BFF_URL` and `WEB_URL` to the containers, and `HOMESTOCK_PROFILE=local`.
- [ ] **Step 4: Add the four folders to Dependabot's `docker` entries, and `just up` to `AGENTS.md`.**
- [ ] **Step 5: Run `just lint test-fast`, then `just up`.** Expected: PASS, and `just up` ends with every container healthy. Then `just down`.
- [ ] **Step 6: Commit** `feat: run the whole application with just up`.

### Task 6: End-to-end suite

**Files:**
- Create: `e2e/conftest.py`, `e2e/compose.e2e.yaml`, `e2e/pytest.ini`, `e2e/client.py`, `e2e/test_tokens.py`, `e2e/test_sign_in.py`, `e2e/test_streaming.py`
- Modify: `justfile`, `.github/workflows/ci.yml`, `scripts/changed_projects.py`, `tests/test_workflows.py`, `tests/test_changed_projects.py`, `AGENTS.md`

**Interfaces:**
- Consumes: everything above. The suite starts its own Compose project `homestock-e2e` with the profile `app` and `HOMESTOCK_PROFILE=ci`, on ports 28080, 28081, 28025, 21025 and 25432. `compose.e2e.yaml` publishes Java on 28082 and Python on 28084, only for this suite.
- Produces: `just e2e` (also `test-e2e`, `lint-e2e`, `format-e2e`), and a CI job `e2e` that `ci` waits for.

- [ ] **Step 1: Write the tooling tests**: `test_workflows.py` expects the job `e2e`, and `test_changed_projects.py` maps `e2e/` to the project `e2e`. Run `just test-fast-tooling`. Expected: FAIL. Then add the job, the project and the recipes. `just test` runs the suite too. Run again. Expected: PASS.
- [ ] **Step 2: Write `client.py`**: a cookie-keeping HTTP client that signs in through `/oauth2/authorization/homestock` and Keycloak's form, reads the CSRF cookie and measures when each streamed event arrives. Standard library only, like `deploy/tests/oidc.py`.
- [ ] **Step 3: Write `test_tokens.py`.** Java accepts the token the BFF exchanged for it, and the one Python exchanged. Python accepts only the BFF's. Both refuse the raw login token and a token for the other service. They also refuse a token for them from a calling client that the test creates through the admin API. An expired token is refused too: the lifetime is shortened to 10 seconds, and the test waits 21 seconds.
- [ ] **Step 4: Write `test_sign_in.py`.** `test_user_sees_own_name`: signed in as Anna, `/api/me` through Traefik gives "Anna Adams" with client `homestock-bff`, and `/api/agent/whoami` gives the same id with client `homestock-agent`. `test_returns_to_page`. `test_session_survives_bff_restart`. `test_session_outlives_its_tokens`, with the 10-second lifetime. `test_ended_keycloak_session_gives_401`. `test_sign_out_ends_both_sessions`: after it, `/api/me` gives 401, and starting a sign-in again shows Keycloak's form.
- [ ] **Step 5: Write `test_streaming.py`**, with the limits of spec 3.7, through Traefik and the BFF, signed in. 20 events: the first within 1 second, no gap above 1 second, and at least 9 seconds from first to last, so they did not come in one batch. 240 events at 0.5 seconds arrive in full. After disconnecting, Python's log shows `stream-check cancelled` within 5 seconds.
- [ ] **Step 6: Run `just e2e`.** Expected: FAIL until the parts fit together, then PASS. Each fix gets its own test, in the task that owns the part. If streaming fails and configuration cannot fix it, stop and ask: ADR 2 names the way back.
- [ ] **Step 7: Commit** `test: check sign-in, tokens and streaming end to end`.

### Task 7: Check by hand and record the result

- [ ] **Step 1: `just up`, then sign in as Anna in a browser at `http://localhost:8080`.** Expected: "Signed in as Anna Adams". Sign out, and Keycloak asks for the password again. Repeat with the BFF and Vite run from the computer, `just infra` and the commands in `AGENTS.md`.
- [ ] **Step 2: Record the streaming result in ADR 2**, with the `write-adr` skill: the risk is resolved, and the fallback is no longer needed.
- [ ] **Step 3: Run `just lint test`.** Expected: PASS.
- [ ] **Step 4: Commit** `docs: record that streaming works through the bff`.
