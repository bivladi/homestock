import subprocess
import sys
from pathlib import Path

import pytest
from changed_projects import projects_for
from conftest import ROOT, git

ALL = ["java", "agent", "web", "tooling", "stack", "e2e"]


@pytest.mark.parametrize(
    ("paths", "expected"),
    [
        (["backend/src/A.java"], ["java"]),
        (["bff/build.gradle.kts"], ["java"]),
        (["build-logic/x.kts"], ["java"]),
        (["gradle/libs.versions.toml", "settings.gradle.kts", "gradlew"], ["java"]),
        (["agent/src/a.py"], ["agent"]),
        (["web/src/App.tsx"], ["web"]),
        (["contracts/openapi.yaml"], ["java", "web", "tooling"]),
        (["deploy/compose/compose.yaml"], ["stack"]),
        (["deploy/tests/test_postgres.py"], ["stack"]),
        (["e2e/test_sign_in.py", "e2e/compose.e2e.yaml"], ["e2e"]),
        (["scripts/check_tools.py"], ["tooling"]),
        ([".claude/skills/write-adr/SKILL.md"], ["tooling"]),
        (["docs/adr/0001-x.md", "AGENTS.md", "CLAUDE.md"], ["tooling"]),
        (["agent/CLAUDE.md"], ["agent", "tooling"]),
        (["docs/specs/001-foundation.md", "README.md", "LICENSE"], []),
        (["agent/uv.lock"], ["agent", "tooling", "stack"]),
        (["agent/pyproject.toml"], ["agent", "tooling", "stack"]),
        (["web/package.json"], ["web", "tooling"]),
        (["web/pnpm-lock.yaml"], ["web", "tooling"]),
        (["web/.nvmrc", "web/.prettierrc.json"], ["web", "tooling"]),
        (["justfile"], ALL),
        ([".github/workflows/ci.yml"], ALL),
        (["something/new.txt"], ALL),
        (["web/a file.ts", "agent/b.py"], ["agent", "web"]),
        ([], []),
    ],
)
def test_projects_for(paths: list, expected: list) -> None:
    assert projects_for(paths) == expected


def run(repo: Path, *args: str) -> str:
    script = ROOT / "scripts" / "changed_projects.py"
    result = subprocess.run(
        [sys.executable, str(script), *args],
        cwd=repo,
        check=True,
        capture_output=True,
        encoding="utf-8",
    )
    return result.stdout


def add_file(repo: Path, name: str) -> None:
    (repo / name).write_text("hello\n")
    commit_all(repo)


def commit_all(repo: Path) -> None:
    git(repo, "add", "--all")
    git(repo, "commit", "--no-verify", "--message=change")


def test_move_between_projects_selects_both(repo_copy: Path) -> None:
    add_file(repo_copy, "agent/moved.txt")
    git(repo_copy, "mv", "agent/moved.txt", "web/moved.txt")
    commit_all(repo_copy)

    assert run(repo_copy, "--base", "HEAD~1").split() == ["agent", "web"]


def test_deleted_file_selects_its_project(repo_copy: Path) -> None:
    add_file(repo_copy, "web/deleted.txt")
    (repo_copy / "web/deleted.txt").unlink()
    commit_all(repo_copy)

    assert run(repo_copy, "--base", "HEAD~1").split() == ["web"]


def test_unknown_base_selects_everything(repo_copy: Path) -> None:
    assert run(repo_copy, "--base", "f" * 40).split() == ALL


def test_new_file_with_a_space_selects_its_project(repo_copy: Path) -> None:
    (repo_copy / "web/src/new file.ts").write_text("export {};\n")
    commit_all(repo_copy)

    assert run(repo_copy, "--base", "HEAD~1").split() == ["web"]
