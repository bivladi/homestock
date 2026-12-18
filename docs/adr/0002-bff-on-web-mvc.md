# 2. Keep tokens in a gateway with server-side sessions, built on Web MVC

Status: accepted · 2026-12-16

## Context

Users sign in through Keycloak from a browser. Any token the browser can read can be stolen by a script that gets into the page. We also want sessions to survive a restart, and to run as few parts as possible. Answers from the agent are streamed to the browser.

## Decision

The browser talks only to a backend for frontend (BFF), built with the Web MVC variant of Spring Cloud Gateway. The BFF performs the sign-in, keeps the tokens in a session stored in Postgres, and gives the browser an HTTP-only cookie. It contains no business logic.

## Alternatives considered

- **Tokens in the browser, without a BFF**: one service fewer and no session storage. Rejected because a single script injection would expose the user's tokens.
- **The reactive variant of the gateway with sessions in Redis**: the longer-established variant, and a natural fit for streaming. Rejected because Spring Session documents Postgres only for servlet applications, so it would add Redis to run and back up, and a second programming model next to the servlet-based Java application.

## Consequences

- Tokens never reach the browser, and signing out removes them.
- Postgres is the only data store we run.
- Every request passes through one more service, which must be up for anything to work.
- Cookies make us responsible for protection against cross-site request forgery.
- The documentation does not cover streaming through this variant. Step 3 of phase 0 tests it. If it fails, we return to the reactive variant.
  - 2026-12-18: the check passed, with sign-in and sessions in Postgres, through Traefik. Events arrive one by one, a 2-minute stream is not cut off, and Python stops within 5 seconds after the client leaves. `e2e/test_streaming.py` repeats it on every pull request, so the fallback is no longer planned.
