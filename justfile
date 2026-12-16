pytest := "uv run --no-project --python 3.13 --with pytest==9.2.0 --with pyyaml==6.0.5 pytest"
ruff := "uv run --project agent ruff"
actionlint := "uvx --from actionlint-py==1.7.12.25 actionlint"
tooling := "scripts tests .claude/hooks"

# List the available commands
default:
    @just --list

# Prepare this computer: check tools, enable git hooks, install dependencies
setup:
    git config core.hooksPath .githooks
    python3 scripts/check_tools.py
    uv sync --project agent
    pnpm --dir web install --frozen-lockfile

# Run all checks without tests
lint: lint-java lint-agent lint-web lint-tooling

# Run the unit tests, without Docker
test-fast: test-fast-java test-fast-agent test-fast-web test-fast-tooling

# Run all tests
test: test-java test-agent test-web test-tooling

# Format all files
format: format-java format-agent format-web format-tooling

lint-java:
    ./gradlew spotlessCheck compileTestJava

test-fast-java:
    ./gradlew test

test-java: test-fast-java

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
