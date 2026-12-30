pytest := "uv run --no-project --python 3.13 --with pytest==9.2.0 --with pyyaml==6.0.5 pytest"
playwright := "playwright==1.66.1"
pytest_e2e := replace(pytest, "--with pytest", "--with " + playwright + " --with pytest")
ruff := "uv run --project agent ruff"
actionlint := "uvx --from actionlint-py==1.7.12.25 actionlint"
tooling := "scripts tests .claude/hooks"
compose := "docker compose --file deploy/compose/compose.yaml"

# List the available commands
default:
    @just --list

# Prepare this computer: check tools, enable git hooks, install dependencies
setup:
    git config core.hooksPath .githooks
    python3 scripts/check_tools.py
    uv sync --project agent
    pnpm --dir web install --frozen-lockfile

# Start Postgres, Keycloak, Mailpit and Traefik, and wait until they are ready
infra:
    {{ compose }} up --detach --wait
    @echo "Homestock http://localhost:${HOMESTOCK_PORT:-8080}"
    @echo "Keycloak  http://localhost:${KEYCLOAK_PORT:-8081}"
    @echo "Mailpit   http://localhost:${MAILPIT_PORT:-8025}"

# Build and start the whole application, and wait until it is ready
up: build-app
    BFF_URL=http://bff:8083 WEB_URL=http://web:8080 {{ compose }} --profile app up --detach --wait --build

# Build what the application's images copy
[private]
build-app:
    ./gradlew :backend:bootJar :bff:bootJar
    cd web && pnpm build

# Run the end-to-end tests, in their own copy of the whole application
e2e: test-e2e

# Stop the local stack and keep its database
down:
    {{ compose }} --profile app down

# Stop the local stack and delete all its data
[confirm("This deletes all local Homestock data. Continue? (y/N)")]
infra-reset:
    {{ compose }} down --volumes

# Run the application in k3s on this computer, as on a server. Needs k3d
cluster: build-app
    deploy/cluster/local.sh

# Delete that cluster and its data
cluster-down:
    k3d cluster delete homestock

# Test the application in that cluster
[positional-arguments]
test-cluster *args:
    deploy/cluster/test-local.sh "$@"

# Test a running server. docs/runbooks/server.md says which ONLINE_ variables it needs
[positional-arguments]
test-online *args: browser
    {{ pytest_e2e }} e2e/online "$@"

# Run a commit of main on the server. docs/runbooks/server.md says what must exist first
deploy commit:
    uv run --no-project --python 3.13 python scripts/deploy.py {{ quote(commit) }}

# Run all checks without tests
lint: lint-java lint-agent lint-web lint-tooling lint-stack lint-e2e

# Run the unit tests, without Docker
test-fast: test-fast-java test-fast-agent test-fast-web test-fast-tooling test-fast-stack test-fast-e2e

# Run all tests. Docker must be running
test: test-java test-agent test-web test-tooling test-stack test-e2e

# Format all files
format: format-java format-agent format-web format-tooling format-stack format-e2e

lint-java:
    ./gradlew spotlessCheck compileTestJava compileIntegrationTestJava

test-fast-java:
    ./gradlew test

test-java:
    ./gradlew test integrationTest

format-java:
    ./gradlew spotlessApply

[working-directory: 'agent']
lint-agent:
    uv run ruff check .
    uv run ruff format --check .
    uv run mypy

[working-directory: 'agent']
test-fast-agent:
    uv run pytest tests/unit

test-agent: test-fast-agent

[working-directory: 'agent']
format-agent:
    uv run ruff check --fix .
    uv run ruff format .

[working-directory: 'web']
lint-web:
    pnpm lint
    pnpm typecheck
    pnpm format:check

[working-directory: 'web']
test-fast-web:
    pnpm test

test-web: test-fast-web

[working-directory: 'web']
format-web:
    pnpm format

lint-tooling:
    {{ ruff }} check {{ tooling }}
    {{ ruff }} format --check {{ tooling }}
    {{ actionlint }}

test-fast-tooling:
    {{ pytest }} tests

test-tooling: test-fast-tooling

format-tooling:
    {{ ruff }} check --fix {{ tooling }}
    {{ ruff }} format {{ tooling }}

lint-stack:
    {{ compose }} config --quiet
    helm lint --strict --quiet deploy/helm/homestock --set url=https://app.test,authUrl=https://auth.test,images.tag=test
    {{ ruff }} check deploy/tests
    {{ ruff }} format --check deploy/tests

test-fast-stack:
    {{ pytest }} deploy/tests -m "not docker"

test-stack:
    {{ pytest }} deploy/tests

format-stack:
    {{ ruff }} check --fix deploy/tests
    {{ ruff }} format deploy/tests

lint-e2e:
    {{ compose }} --file e2e/compose.e2e.yaml --profile app config --quiet
    {{ ruff }} check e2e
    {{ ruff }} format --check e2e

test-fast-e2e:
    {{ pytest_e2e }} e2e -m "not docker"

test-e2e: build-app browser
    {{ pytest_e2e }} e2e

# Download the browser of the end-to-end tests, unless it is already there
[private]
browser:
    uvx --from {{ playwright }} playwright install chromium --only-shell

format-e2e:
    {{ ruff }} check --fix e2e
    {{ ruff }} format e2e
