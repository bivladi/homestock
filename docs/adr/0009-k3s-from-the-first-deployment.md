# 9. Run on k3s from the first deployment

Status: accepted · 2026-12-30

## Context

The [high-level design](../high-level-design.md#11-delivery-and-runtime) wants k3s on one virtual machine once Homestock is in production, in Phase 3. Before that, Phase 1 puts the application online for the first time, with test data only. The [spec](../specs/002-core-domain.md#35-first-deployment) left open whether that starts with k3s or with the Docker Compose file we already have. Money is limited to 50 USD a month for everything, so memory matters.

## Decision

The first deployment runs on k3s already, on one virtual machine.

- One Helm chart, `deploy/helm/homestock`, describes the application. The same chart runs in k3d on a developer's computer and on the server.
- A person deploys a commit of `main` from their own computer, through SSH. GitHub gets no access to the server.
- Postgres is a plain container with a volume. The server is set up by hand, with a [runbook](../runbooks/server.md).

## Alternatives considered

- **Docker Compose on the server first**: the file exists, everybody can read it, and it saves the 1.1 GB that k3s needs. Rejected because certificates, secrets, updates with a way back and limits would be built twice, and the first version thrown away in Phase 3.
- **A managed platform, such as a hosted Kubernetes or an application platform**: no server to look after. Rejected because Keycloak, two Java services, Python and Postgres would each be paid for, which does not fit the budget.
- **k3s with Argo CD, CloudNativePG and Terraform at once**: the final form from the start. Rejected because they serve automation and backups, and test data needs neither.

## Consequences

- Phase 3 adds to what runs instead of replacing it, and the memory for all of it was measured before a server was ordered.
- What fails on the server can be tried on a computer, with the same chart.
- Kubernetes is more to learn and to look after than Compose, for one machine and one copy of each service.
- A deployment stops the application for about a minute, and longer when the new version is broken, because there is no memory for two copies.
- Pull requests check the chart but do not start it. `just test-cluster` has to be run by a person.
- The local stack stays in Docker Compose, so a new setting has to be made in two places.
- Look at this again when Argo CD arrives, or when memory becomes too small for one machine.
