pytest := "uv run --no-project --python 3.13 --with pytest==9.2.0 --with pyyaml==6.0.5 pytest"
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
up:
    ./gradlew :backend:bootJar :bff:bootJar
    cd web && pnpm build
    BFF_URL=http://bff:8083 WEB_URL=http://web:8080 {{ compose }} --profile app up --detach --wait --build

# Stop the local stack and keep its database
down:
    {{ compose }} --profile app down

# Stop the local stack and delete all its data
[confirm("This deletes all local Homestock data. Continue? (y/N)")]
infra-reset:
    {{ compose }} down --volumes

# Run all checks without tests
lint: lint-java lint-agent lint-web lint-tooling lint-stack

# Run the unit tests, without Docker
test-fast: test-fast-java test-fast-agent test-fast-web test-fast-tooling test-fast-stack

# Run all tests. Docker must be running
test: test-java test-agent test-web test-tooling test-stack

# Format all files
format: format-java format-agent format-web format-tooling format-stack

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
    {{ ruff }} check deploy/tests
    {{ ruff }} format --check deploy/tests

test-fast-stack:
    {{ pytest }} deploy/tests -m "not docker"

test-stack:
    {{ pytest }} deploy/tests

format-stack:
    {{ ruff }} check --fix deploy/tests
    {{ ruff }} format deploy/tests
