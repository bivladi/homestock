# 4. Exchange tokens for each service, and give users our own ids

Status: accepted · 2026-12-16

## Context

A request can pass from the BFF to Python and on to Java. Java must apply the user's permissions and record whether the user acted directly or through the agent. A token taken from one service should be of little use elsewhere. We also want to be able to replace Keycloak later.

## Decision

Each service accepts only tokens issued for it. The BFF, and Python when it calls Java, exchange the token they hold for one aimed at the next service, using the OAuth 2.0 standard for token exchange (RFC 8693). Java reads the user from the token and the calling application from its client id.

Java gives each person its own id, linked to the issuer and the id the identity provider uses. All other data refers to our id.

## Alternatives considered

- **Passing the user's login token to every service**: nothing to exchange or configure. Rejected because a token taken from any service would work on all of them, and Java could not tell the agent from the user.
- **A technical account for the agent**: easy to set up. Rejected because Java would have to trust the agent to name the right user, and an error there would expose other people's data.
- **Keycloak's delegation feature**: puts user and agent into the token in a standard way. Rejected for now because it is still a preview and off by default.
- **Using Keycloak's user id as our own**: saves a table. Rejected because a new identity provider would hand out new ids, and every table that mentions a user would have to change.

## Consequences

- A token stolen from one service is refused by the others.
- The audit trail can show both the user and the agent.
- Signing in and calling services depend on careful Keycloak settings, which are easy to get wrong. Automated tests must check that wrong tokens are refused.
- The first call to a service takes an extra request to Keycloak, until the token is cached.
- Not every identity provider supports this exchange. Check it before replacing Keycloak.
