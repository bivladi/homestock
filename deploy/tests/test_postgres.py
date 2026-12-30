"""Each service can reach its own data and nothing else."""

import subprocess
from pathlib import Path

import pytest
from conftest import COMPOSE_FILE, Stack

pytestmark = pytest.mark.docker

SCHEMAS = {"core_app": "core", "ai_app": "ai", "bff_app": "bff"}


def password(user: str) -> str:
    return f"{user.replace('_', '-')}-local-only"


def psql(
    stack: Stack, user: str, sql: str, database: str = "homestock", secret: str = ""
) -> subprocess.CompletedProcess:
    return stack.compose(
        "exec",
        "--no-TTY",
        "--env",
        f"PGPASSWORD={secret or password(user)}",
        "postgres",
        "psql",
        # Over the network. Local connections need no password and would prove nothing.
        "--host=postgres",
        f"--username={user}",
        f"--dbname={database}",
        "--set=ON_ERROR_STOP=1",
        "--tuples-only",
        "--no-align",
        "--quiet",
        f"--command={sql}",
        check=False,
    )


@pytest.mark.parametrize("user", SCHEMAS)
def test_user_can_use_own_schema(stack: Stack, user: str) -> None:
    result = psql(
        stack,
        user,
        "create table own (word text); insert into own values ('hello');"
        " select word, schemaname from own, pg_tables where tablename = 'own'; drop table own",
    )

    assert result.returncode == 0, result.stderr
    assert result.stdout.strip() == f"hello|{SCHEMAS[user]}"


@pytest.mark.parametrize(
    ("user", "owner"), [(user, owner) for user in SCHEMAS for owner in SCHEMAS if user != owner]
)
def test_user_cannot_read_another_schema(stack: Stack, user: str, owner: str) -> None:
    assert psql(stack, owner, "create table private (word text)").returncode == 0
    try:
        result = psql(stack, user, f"select * from {SCHEMAS[owner]}.private")
    finally:
        assert psql(stack, owner, "drop table private").returncode == 0

    assert result.returncode != 0
    assert f"permission denied for schema {SCHEMAS[owner]}" in result.stderr


@pytest.mark.parametrize("user", SCHEMAS)
def test_user_cannot_create_in_public(stack: Stack, user: str) -> None:
    result = psql(stack, user, "create table public.shared (word text)")

    assert result.returncode != 0
    assert "permission denied for schema public" in result.stderr


@pytest.mark.parametrize(
    ("user", "database"),
    [*((user, "keycloak") for user in SCHEMAS), ("keycloak", "homestock")],
)
def test_databases_are_separate(stack: Stack, user: str, database: str) -> None:
    result = psql(stack, user, "select 1", database=database)

    assert result.returncode != 0
    assert f'permission denied for database "{database}"' in result.stderr


def test_wrong_password_is_refused(stack: Stack) -> None:
    result = psql(stack, "core_app", "select 1", secret="wrong")

    assert result.returncode != 0
    assert "password authentication failed" in result.stderr


def test_second_start_keeps_data(stack: Stack) -> None:
    assert psql(stack, "core_app", "create table kept (word text)").returncode == 0
    stack.compose("down")
    stack.start()

    result = psql(stack, "core_app", "select count(*) from kept; drop table kept")

    assert result.returncode == 0, result.stderr
    assert result.stdout.strip() == "0"


def test_not_ready_after_a_failed_setup(tmp_path: Path) -> None:
    """Postgres itself starts again after a failed setup, but without all users and schemas."""
    script = (COMPOSE_FILE.parent / "postgres" / "init.sh").read_text(encoding="utf-8")
    last_step = "add_service bff_app bff "
    assert script.rstrip().splitlines()[-1].startswith(last_step)
    broken_script = tmp_path / "init.sh"
    broken_script.write_text(
        # Postgres refuses schema names that start with pg_.
        script.replace(last_step, "add_service bff_app pg_bff ")
    )
    broken_script.chmod(0o755)
    override = tmp_path / "broken.yaml"
    override.write_text(
        "services:\n"
        "  postgres:\n"
        "    ports: !reset []\n"
        "    volumes:\n"
        f"      - {broken_script}:/docker-entrypoint-initdb.d/init.sh:ro\n"
    )
    broken = Stack("homestock-test-broken", [COMPOSE_FILE, override])
    broken.remove()
    try:
        first = broken.compose("up", "--detach", "--wait", "postgres", check=False)
        second = broken.compose("up", "--detach", "--wait", "postgres", check=False)
    finally:
        broken.remove()

    assert first.returncode != 0
    assert second.returncode != 0
    assert "is unhealthy" in second.stderr
