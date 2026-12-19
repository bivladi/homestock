"""The CI check that refuses changes to migrations that are already on main."""

import subprocess
import sys
from pathlib import Path

import pytest
from conftest import git

MIGRATIONS = "backend/src/main/resources/db/migration"


def check(repo: Path) -> subprocess.CompletedProcess:
    script = repo / "scripts/check_migrations.py"
    return subprocess.run(
        [sys.executable, str(script), "--base", "main"],
        cwd=repo,
        capture_output=True,
        encoding="utf-8",
    )


@pytest.fixture
def branch(repo_copy: Path) -> Path:
    git(repo_copy, "switch", "--create", "feature")
    return repo_copy


def commit(repo: Path) -> None:
    git(repo, "add", "--all")
    git(repo, "commit", "--no-verify", "--message=change")


def test_refuses_a_changed_migration(branch: Path) -> None:
    path = branch / MIGRATIONS / "V1__app_user.sql"
    path.write_text(path.read_text() + "-- changed\n")
    commit(branch)

    result = check(branch)

    assert result.returncode == 1
    assert f"{MIGRATIONS}/V1__app_user.sql" in result.stdout


def test_refuses_a_renamed_migration(branch: Path) -> None:
    git(branch, "mv", f"{MIGRATIONS}/V1__app_user.sql", f"{MIGRATIONS}/V1__user.sql")
    commit(branch)

    result = check(branch)

    assert result.returncode == 1
    assert f"{MIGRATIONS}/V1__app_user.sql" in result.stdout


def test_refuses_a_deleted_migration(branch: Path) -> None:
    git(branch, "rm", "--quiet", f"{MIGRATIONS}/V1__app_user.sql")
    commit(branch)

    result = check(branch)

    assert result.returncode == 1
    assert f"{MIGRATIONS}/V1__app_user.sql" in result.stdout


def test_accepts_a_new_migration_and_other_changes(branch: Path) -> None:
    (branch / MIGRATIONS / "V99__new.sql").write_text("select 1;\n")
    (branch / "README.md").write_text("changed\n")
    commit(branch)

    result = check(branch)

    assert result.returncode == 0, result.stdout


def test_fails_when_the_base_is_unknown(branch: Path) -> None:
    script = branch / "scripts/check_migrations.py"
    result = subprocess.run(
        [sys.executable, str(script), "--base", "no-such-ref"], cwd=branch, capture_output=True
    )

    assert result.returncode != 0
