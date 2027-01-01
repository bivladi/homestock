# Phase 1, Step 4: First Deployment Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** We know how much memory Homestock needs before a server is ordered, and then it runs online with HTTPS and test data only.

**Architecture:** One Helm chart describes the application. It is installed first in k3s on this computer (k3d), limited to the memory of the planned server, and later unchanged on the server. `main` builds the images; a person deploys one of them from their own computer through SSH.

**Tech Stack:** k3s 1.37, k3d 5.9, Helm 4, cert-manager, the Traefik that k3s brings, GHCR. For the measurement only: Argo CD, Grafana, Loki, Tempo, Alloy, Prometheus, CloudNativePG.

**Spec:** [docs/specs/002-core-domain.md](../specs/002-core-domain.md), sections 2.8, 3.5, 4 and 5.

## Two pull requests

The server can only run images that `main` has built, and the size of the server depends on the measurement. So this step stops in the middle:

- **4a, tasks 1 to 7:** everything on this computer, and the measurement. Costs nothing.
- **Then the owner** reads the numbers, merges, and orders the server.
- **4b, task 8:** online.

## Decisions for approval

1. **k3s from the start, not Docker Compose first.** The local test needs the Kubernetes files anyway, and the design wants k3s in the end. Compose would use less memory but be thrown away in Phase 3. ADR 9 records it.
2. **Hetzner, one VM with 8 GB (CX33) if everything fits, else 16 GB (CX43).** Third-party price lists of November and December 2026 say €8.99 and €16.49 a month with an IPv4 address, without VAT; both are within the design's €9 to 17. Hetzner's own page showed these cheap models as "currently not available", so the owner checks price and stock when ordering. Images are built for x86 and ARM, so the ARM models (CAX21, CAX31) are a way out.
3. **It fits in 8 GB when the application and the additions of Phase 3 together stay under 6 GB at their peak**, with no container killed or restarted. The other 1.6 GB are for the agent's work in Phase 2 and the operating system.
4. **Deploying is a command on the owner's computer** (`just deploy <commit>`), through SSH. GitHub gets no access to the server, and the port of Kubernetes stays closed. Argo CD replaces this in Phase 3.
5. **The server is set up by hand, with a runbook.** Terraform comes with Phase 3: for one VM without data it saves little now, and it needs a place for its own secrets.
6. **Postgres is a plain container with a volume.** CloudNativePG comes with the backups in Phase 3. Until then all data may be deleted at any time.
7. **Two addresses:** `homestock.<domain>` and `auth.<domain>`. Keycloak's admin pages are not reachable from the internet, only through SSH.
8. **CI checks the chart but does not start k3s.** A cluster in every pull request would add minutes for files that rarely change. `just test-cluster` does it on this computer before a deployment.

## What the owner has to do

| When | What |
|---|---|
| Before task 5 | Give Docker Desktop at least 12 GB of memory (now 8 GB): the test cluster alone gets 7.6 GB. Free about 25 GB on the disk (now 12 GB) |
| Before task 5 | Agree to install `k3d` and `helm` with Homebrew |
| After 4a | Choose the size of the server, merge |
| Before task 8 | Hetzner account, server, firewall; a domain with two A records; make the four images on GHCR public |

## Global Constraints

- Branch `phase-1/step-4-deployment`, later `phase-1/step-4-online`. Commits follow Conventional Commits and have no `Co-Authored-By` line for an AI tool.
- **Test data only.** Nobody can register, and only test accounts exist (Anna and Ben), with passwords that are not in the repository. Mailpit is not open to the internet.
- Keycloak's link to confirm a new address is valid for 24 hours. Other links keep their 5 minutes.
- Open to the internet: ports 80 (redirects to HTTPS), 443 and 22 (SSH with a key only). Never 6443, 5432, 8025, 1025 or 9000.
- Every image and chart has a fixed version; images also a digest. A version is at least 7 days old.
- No secret in the repository, in the output of a command, in Helm values or in GitHub.
- The developer's own stack (`homestock` in Docker, port 8080) and other contexts of `kubectl` are never touched. Every command names its context.
- The local cluster uses ports 28443 and 28880 on 127.0.0.1.

## Review Focus

1. **A deployment to the wrong cluster:** `just deploy` and `just cluster` name their context, and refuse when it is missing. → Task 7
2. **Deploying twice, or a new version:** passwords, data and sessions stay; a second run changes no secret. → Task 4
3. **A broken version:** the old one comes back by itself, and the command fails. → Task 7
4. **The server restarts:** everything comes back without a person. → Tasks 4 and 8
5. **A way in that nobody thought of:** Keycloak's registration address opened directly, `/admin`, `/realms/master`, the test endpoints of the agent, `/actuator`. → Task 4

## File Structure

```text
deploy/
├── compose/postgres/init.sh        passwords from the environment
├── helm/homestock/
│   ├── Chart.yaml  values.yaml
│   ├── files/                      links to compose.yaml, init.sh and the realm in deploy/compose
│   └── templates/                  one file per service, ingress.yaml, certificates.yaml
├── cluster/
│   ├── k3d.yaml                    the local cluster
│   ├── secrets.sh                  makes the secrets that are missing
│   └── phase3/                     values of the additions, for the measurement only
└── tests/test_chart.py             checks the rendered chart
e2e/online/test_online.py           the gate and the closed doors, against any address
scripts/measure_memory.py
scripts/deploy.py
.github/workflows/images.yml
docs/runbooks/server.md             how to set up, deploy, look inside; the measured numbers
docs/adr/0009-….md
```

---

## Pull request 4a

### Task 1: A link that is valid for 24 hours

**Files:** modify `deploy/compose/keycloak/homestock-realm.json`, `deploy/tests/test_realm_file.py`, `deploy/tests/test_keycloak.py`, `README.md`.

- [ ] **Step 1: Write the failing tests.** In `test_realm_file.py`:

```python
def test_only_the_link_that_confirms_an_address_lives_long() -> None:
    assert REALM["attributes"]["actionTokenGeneratedByUserLifespan.verify-email"] == "86400"
    assert REALM["actionTokenGeneratedByUserLifespan"] == 300
```

  In `test_keycloak.py`: after a registration, the `exp` minus `iat` of the token in the emailed link is 86400; in the link of a password reset it is 300.
- [ ] **Step 2:** `just test-stack` → FAIL. **Step 3:** Add both settings. The key is `"actionTokenGeneratedByUserLifespan" + "." + "verify-email"` in Keycloak 26.8.4 (`RealmAdapter`, `VerifyEmailActionToken`).
- [ ] **Step 4:** `just lint-stack test-stack` → PASS. The README says that an existing local stack needs `just infra-reset` for this. **Commit** `feat: a link to confirm an address is valid for 24 hours`

### Task 2: Images from main

**Files:** create `.github/workflows/images.yml`; modify `tests/test_workflows.py`.

**Interfaces:** Produces `ghcr.io/bivladi/homestock-{backend,bff,agent,web}:<full commit id>`, for `linux/amd64` and `linux/arm64`.

- [ ] **Step 1: Write the failing test** `test_images_are_built_only_from_main`: the workflow runs on `push` to `main` alone, has `packages: write` only in its one job, and pushes the four names with `${{ github.sha }}` and no `latest`. Add the workflow to `test_only_known_workflows_may_write`.
- [ ] **Step 2:** `just test-fast-tooling` → FAIL. **Step 3: Implement** with `docker/setup-qemu-action`, `setup-buildx-action`, `login-action` and `build-push-action`, pinned by commit like the others. The jars and `web/dist` are built once, before the images, with `just build-app`.
- [ ] **Step 4:** `just lint-tooling test-fast-tooling` → PASS. **Step 5:** build all four for both platforms here without pushing (`docker buildx build --platform linux/amd64,linux/arm64`) → no error. **Commit** `ci: build the images on main`

### Task 3: The chart

**Files:** create `deploy/helm/homestock/`, `deploy/tests/test_chart.py`; modify `deploy/compose/postgres/init.sh`, `justfile` (`lint-stack` also runs `helm lint --strict`), `scripts/check_tools.py`, `.github/workflows/ci.yml` (Helm in the job `stack`).

**Interfaces:**
- Values: `url`, `authUrl` (such as `https://homestock.example.org`), `images.tag`, `images.registry` (`ghcr.io/bivladi`), `issuer` (`selfsigned`, `letsencrypt-staging` or `letsencrypt`).
- Consumes the Kubernetes secret `homestock` with the keys `postgres-password`, `keycloak-db-password`, `core-db-password`, `ai-db-password`, `bff-db-password`, `keycloak-admin-password`, `bff-client-secret`, `agent-client-secret`, `test-user-password`.
- Produces the services `postgres`, `keycloak`, `mailpit`, `backend`, `bff`, `agent`, `web` in the namespace `homestock`.

- [ ] **Step 1: Write the failing tests** in `test_chart.py`. They read `helm template` with example values and need no Docker:
  - `test_nobody_can_register`: the realm has `registrationAllowed` false, and otherwise equals the local realm except for secrets, passwords and addresses.
  - `test_no_secret_is_in_the_chart`: no rendered text contains `local-only`; every password comes from the secret `homestock`.
  - `test_only_the_app_and_the_login_are_public`: the ingresses send `/api/`, `/oauth2/`, `/login/`, `/logout` to `bff`, `/` to `web`, and on the other host only `/realms/homestock/` and `/resources/` to `keycloak`. No service is a `NodePort` or `LoadBalancer`.
  - `test_the_agent_has_no_test_endpoints`: `HOMESTOCK_PROFILE` is `production`; the BFF does not use the profile `local`.
  - `test_every_container_has_limits_and_checks`: a memory request and limit, a readiness probe, no root, no more privileges.
  - `test_images_are_those_of_the_local_stack`: Postgres, Keycloak and Mailpit have the image and digest of `compose.yaml`; ours have the given tag.
- [ ] **Step 2:** `just test-fast-stack` → FAIL. **Step 3: Implement.**
  - `files/` holds symbolic links into `deploy/compose`, so images, database setup and realm are written once. The realm template reads the file with `fromJson`, sets `registrationAllowed`, and puts `${…}` where secrets go; Keycloak fills them from its environment, as it does for `HOMESTOCK_URL` today.
  - `init.sh` takes `KEYCLOAK_DB_PASSWORD`, `CORE_DB_PASSWORD`, `AI_DB_PASSWORD` and `BFF_DB_PASSWORD`, each with today's value as its default.
  - Keycloak runs `start`, not `start-dev`: `KC_HTTP_ENABLED=true`, `KC_PROXY_HEADERS=xforwarded`, `KC_CACHE=local`, `KC_HOSTNAME` from `authUrl`, `KC_HOSTNAME_BACKCHANNEL_DYNAMIC=true`.
  - Memory limits to begin with: Keycloak 1 GiB, backend 768 MiB, BFF 512 MiB, Postgres 512 MiB, agent 256 MiB, web and Mailpit 64 MiB. Java gets `-XX:MaxRAMPercentage=50`. Task 5 corrects them.
  - One pod each, replaced and not doubled during an update (`Recreate`): a short break saves the memory of a second copy.
  - `http` redirects to `https` through a Traefik middleware on our own hosts only, so the check of Let's Encrypt still gets through.
- [ ] **Step 4:** `just lint-stack test-stack test-e2e` → PASS (the local stack uses the changed `init.sh`). **Commit** `feat(deploy): a Helm chart for the whole application`

### Task 4: The application in k3s on this computer

**Files:** create `deploy/cluster/k3d.yaml`, `deploy/cluster/secrets.sh`, `e2e/online/test_online.py`; modify `e2e/screens.py`, `e2e/test_inventory.py`, `e2e/pytest.ini`, `justfile`.

**Interfaces:**
- `just cluster` creates the cluster `homestock` (context `k3d-homestock`, k3s `v1.37.4-k3s1`, memory `7600m`), imports the images built here, installs cert-manager and the chart, and waits. `just cluster-down` deletes it. Address: `https://homestock.localhost:28443`, `https://auth.localhost:28443`.
- `secrets.sh <context>` creates the secret `homestock` with random values. When it exists, it changes nothing. It prints no value.
- `just test-online` reads `ONLINE_URL`, `ONLINE_AUTH_URL`, `ONLINE_MAILPIT_URL`, `ONLINE_PASSWORD` and optionally `ONLINE_INSECURE`. `just test-cluster` sets them for the local cluster and opens the way to Mailpit while the tests run.
- `screens.py`: `sign_in(page, email, password=PASSWORD)` and `run_out_and_restock(anna, ben, household_url)`, the steps of the phase's gate, used by the local and the online test.

- [ ] **Step 1: Write the failing tests** in `test_online.py`, only through a browser and plain requests, because nothing else is reachable online:
  - `test_household_does_not_run_out`: Anna creates a household and invites Ben, Ben follows the link in Mailpit, then `run_out_and_restock`, at 360 px. The household has a random name.
  - `test_nobody_can_register`: the sign-in page has no "Register", and Keycloak's registration address opened directly shows an error and no form.
  - `test_closed_doors`: on the login host `/admin/`, `/realms/master/`, `/metrics` and `/health` answer 404. On the app's host, the agent's `/api/agent/whoami` and `/api/agent/stream-check` answer 404 to a signed-in user, and `/actuator` shows the web app's page and no data.
  - `test_http_leads_to_https`, `test_session_cookie_is_secure`.
  - `test_mailpit_is_not_reachable`: ports 8025 and 1025 of the host refuse, and neither address shows Mailpit.
- [ ] **Step 2:** `just test-online` against nothing → FAIL. **Step 3: Implement**, then `just cluster`.
- [ ] **Step 4:** `just test-cluster` → PASS. Prove that the closed doors can fail: allow registration, and route `/admin/`; each is caught. Record it in the ledger.
- [ ] **Step 5: Again and after a restart.** Run `just cluster` a second time: the secret keeps its `resourceVersion`, and Anna still finds her household. `k3d cluster stop` and `start`: `just test-cluster` → PASS without another command.
- [ ] **Step 6:** `just lint test-e2e` → PASS. **Commit** `test(deploy): the gate scenario in k3s on this computer`

### Task 5: How much memory

**Files:** create `scripts/measure_memory.py`, `tests/test_measure_memory.py`, `deploy/cluster/phase3/*.yaml`, `docs/runbooks/server.md` (section "Memory"); modify the limits in `values.yaml`.

**Interfaces:** `measure_memory.py --context <name> --seconds <n>` samples every 5 seconds and prints a table: memory per pod (idle, peak), the node's total without the file cache, and restarts or kills for lack of memory. It exits with 1 when there was one. It works the same on the server.

- [ ] **Step 1: Write the failing test** for the pure part: from recorded samples of `kubectl top` and pod status, the table has the right peak, sum and restarts. `just test-fast-tooling` → FAIL, implement, → PASS.
- [ ] **Step 2: Check the limit is real.** `kubectl get node -o jsonpath='{..status.capacity.memory}'` says about 7.6 GB, not what Docker has. Otherwise the numbers mean nothing: stop and find out.
- [ ] **Step 3: Measure four times:** the application idle for 5 minutes; during three runs of `just test-cluster` in a row; then the same two with the additions of Phase 3 installed. Those are Argo CD, Grafana, Loki, Tempo, Alloy, Prometheus and CloudNativePG, from their official charts, one copy each, keeping data for one day.
- [ ] **Step 4: Correct the limits:** the peak plus a quarter, rounded up to 64 MiB. Measure the last case again → nothing killed or restarted.
- [ ] **Step 5: Write the numbers** and the date into the runbook, with what they do not show: our services send no traces yet, the agent does nothing yet, and this is ARM. Compare the peak with 6 GB and name the server that follows from it.
- [ ] **Step 6: Commit** `docs: how much memory Homestock needs`. If it does not fit in 16 GB either, stop: the plan for Phase 3 changes first (spec 3.5).

### Task 6: The decision

- [ ] **Step 1:** With the `write-adr` skill, ADR 9 "Run on k3s from the first deployment". Alternatives: Docker Compose first; a managed platform. It uses the numbers of task 5. The size of the server is a proposal until the owner has chosen.
- [ ] **Step 2:** `just test-fast-tooling` → PASS. **Commit** `docs: ADR 9, k3s from the first deployment`

### Task 7: Deploying, and the runbook

**Files:** create `scripts/deploy.py`, `tests/test_deploy.py`; modify `docs/runbooks/server.md`, `justfile`, `AGENTS.md` (commands), `docs/process.md` (where to find what), `README.md`.

**Interfaces:** `just deploy <commit>`. It reads `url`, `authUrl` and `issuer` from `deploy/cluster/server.yaml`, which git ignores, and uses the context `homestock-server` only.

- [ ] **Step 1: Write the failing tests**, with a fake `helm`, `kubectl` and `git`:
  - It refuses, before calling Helm: a commit that is not on `origin/main`; a missing context `homestock-server`; a missing `server.yaml`; an image that is not in the registry.
  - It passes the full commit id as `images.tag`, names the context in every call, and lets Helm return to the old version when the new one does not become ready.
  - It prints the version before and after, and no secret.
- [ ] **Step 2:** `just test-fast-tooling` → FAIL. **Step 3: Implement.**
- [ ] **Step 4: Try the way back** on the local cluster: install a tag that does not exist. The command fails, the old version runs, and `just test-cluster` → PASS.
- [ ] **Step 5: Write the runbook** `docs/runbooks/server.md`: order the server (Ubuntu LTS, SSH key, firewall with 22, 80 and 443); install k3s at the fixed version with `--secrets-encryption`; get the access file and rename its context; cert-manager; secrets; DNS; deploy; look at logs, Mailpit and Keycloak's admin pages through SSH; read the test accounts' password; go back a version; delete everything. Each step has its command and what it should print.
- [ ] **Step 6:** Follow the runbook's Kubernetes part word by word against a fresh local cluster. What is unclear or missing is corrected.
- [ ] **Step 7:** `just lint test` → PASS. **Commit** `feat(deploy): deploy a version with one command`

**Finish of 4a:** whole-branch review by a fresh reviewer with the Review Focus above, one fix pass, `prepare-pr`, then the pull request. `just cluster-down`.

---

## Pull request 4b

### Task 8: Online

> **Waits.** On 2026-12-31 the owner moved going online to phase 3. The [runbook](../runbooks/server.md) has the same steps for whoever wants to try it earlier.

Starts when 4a is merged, the images are on GHCR, and the owner has ordered the server and set the two DNS records. The owner types passwords and accepts terms; nothing here creates an account or costs money without them.

- [ ] **Step 1:** Follow the runbook with `issuer: letsencrypt-staging`, so mistakes do not use up the limits of Let's Encrypt. Both certificates are issued. Then `letsencrypt`.
- [ ] **Step 2:** `just deploy <commit of main>` → both addresses answer with a valid certificate.
- [ ] **Step 3:** From another network than the server's: only ports 22, 80 and 443 are open. SSH refuses a password.
- [ ] **Step 4:** `just test-online` against the server → PASS, without `ONLINE_INSECURE`.
- [ ] **Step 5:** Restart the server. Without another command, step 4 passes again.
- [ ] **Step 6:** `measure_memory.py` on the server, idle and during the tests. The numbers go next to those of task 5, and a difference of more than a quarter is explained.
- [ ] **Step 7:** Correct the runbook where it was wrong. The README says that Homestock is online with test data; whether it names the address is the owner's choice. **Commit** `docs: Homestock is online with test data`

---

## Not in this step

Argo CD, signed images, backups, dashboards, alerts, Terraform and real emails (Phase 3); deleting a household (step 5); access for other people. The additions of Phase 3 are installed on this computer only, to be measured, and removed again.
