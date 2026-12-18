import os
import subprocess
from pathlib import Path
from typing import NamedTuple, Optional

import pytest
from conftest import git


class Setup(NamedTuple):
    repo: Path
    remote: Path
    calls: Path
    env_seen: Path


@pytest.fixture
def pushed(repo_copy: Path, tmp_path: Path, monkeypatch: pytest.MonkeyPatch) -> Setup:
    """A repository whose main is on a remote, with a stub `just` that records its calls."""
    remote = tmp_path / "remote.git"
    git(tmp_path, "init", "--bare", "--initial-branch=main", str(remote))
    git(repo_copy, "remote", "add", "origin", str(remote))
    git(repo_copy, "push", "--no-verify", "origin", "main")

    calls, env_seen, stubs = tmp_path / "calls", tmp_path / "env", tmp_path / "stubs"
    stubs.mkdir()
    stub = stubs / "just"
    stub.write_text(f'#!/bin/sh\necho "$@" >> "{calls}"\nenv > "{env_seen}"\n')
    stub.chmod(0o755)
    monkeypatch.setenv("PATH", f"{stubs}{os.pathsep}{os.environ['PATH']}")
    return Setup(repo_copy, remote, calls, env_seen)


def change(repo: Path, name: str, content: str) -> None:
    (repo / name).write_text(content)
    git(repo, "add", "--all")
    git(repo, "commit", "--no-verify", "--message=change")


def push(repo: Path, *args: str, env: Optional[dict] = None) -> subprocess.CompletedProcess:
    return subprocess.run(
        ["git", "push", "origin", *args],
        cwd=repo,
        env=env,
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        encoding="utf-8",
    )


def test_new_branch_checks_only_changed_projects(pushed: Setup) -> None:
    git(pushed.repo, "switch", "--create", "topic")
    change(pushed.repo, "agent/src/homestock_agent/extra.py", "x = 1\n")

    result = push(pushed.repo, "topic")

    assert result.returncode == 0, result.stdout
    assert pushed.calls.read_text() == "lint-agent test-fast-agent\n"


def test_next_push_checks_only_new_commits(pushed: Setup) -> None:
    git(pushed.repo, "switch", "--create", "topic")
    change(pushed.repo, "agent/src/homestock_agent/extra.py", "x = 1\n")
    git(pushed.repo, "push", "--no-verify", "origin", "topic")
    change(pushed.repo, "web/src/extra.ts", "export {};\n")

    push(pushed.repo, "topic")

    assert pushed.calls.read_text() == "lint-web test-fast-web\n"


def test_unknown_history_checks_every_project(pushed: Setup) -> None:
    change(pushed.repo, "docs/note.md", "hello\n")
    git(pushed.repo, "update-ref", "-d", "refs/remotes/origin/main")

    push(pushed.repo, "main:other")

    assert pushed.calls.read_text() == (
        "lint-java test-fast-java lint-agent test-fast-agent "
        "lint-web test-fast-web lint-tooling test-fast-tooling "
        "lint-stack test-fast-stack lint-e2e test-fast-e2e\n"
    )


def test_docs_only_push_runs_nothing(pushed: Setup) -> None:
    change(pushed.repo, "docs/note.md", "hello\n")

    result = push(pushed.repo, "main")

    assert result.returncode == 0, result.stdout
    assert not pushed.calls.exists()


def test_deleting_a_remote_branch_runs_nothing(pushed: Setup) -> None:
    git(pushed.repo, "push", "--no-verify", "origin", "main:old")

    result = push(pushed.repo, "--delete", "old")

    assert result.returncode == 0, result.stdout
    assert not pushed.calls.exists()


def test_child_commands_get_no_git_variables(pushed: Setup) -> None:
    change(pushed.repo, "agent/src/homestock_agent/extra.py", "x = 1\n")
    env = {**os.environ, "GIT_DIR": str(pushed.repo / ".git"), "GIT_WORK_TREE": str(pushed.repo)}

    result = push(pushed.repo, "main", env=env)

    assert result.returncode == 0, result.stdout
    names = {line.split("=")[0] for line in pushed.env_seen.read_text().splitlines()}
    assert not names & {"GIT_DIR", "GIT_INDEX_FILE", "GIT_WORK_TREE"}


def test_refuses_a_branch_that_is_not_checked_out(pushed: Setup) -> None:
    """The checks run on the working copy, so they would test the wrong code."""
    git(pushed.repo, "switch", "--create", "topic")
    change(pushed.repo, "agent/src/homestock_agent/extra.py", "x = 1\n")
    git(pushed.repo, "switch", "main")

    result = push(pushed.repo, "topic")

    assert result.returncode != 0
    assert "refs/heads/topic" in result.stdout
    assert "check it out" in result.stdout
    assert not pushed.calls.exists()


def test_accepts_docs_on_a_branch_that_is_not_checked_out(pushed: Setup) -> None:
    git(pushed.repo, "switch", "--create", "topic")
    change(pushed.repo, "docs/note.md", "hello\n")
    git(pushed.repo, "switch", "main")

    assert push(pushed.repo, "topic").returncode == 0


def test_accepts_an_annotated_tag_of_the_current_commit(pushed: Setup) -> None:
    change(pushed.repo, "agent/src/homestock_agent/extra.py", "x = 1\n")
    git(pushed.repo, "tag", "--annotate", "v1", "--message=v1")

    assert push(pushed.repo, "v1").returncode == 0
    assert pushed.calls.read_text() == "lint-agent test-fast-agent\n"


def test_warns_about_uncommitted_changes(pushed: Setup) -> None:
    change(pushed.repo, "agent/src/homestock_agent/extra.py", "x = 1\n")
    (pushed.repo / "agent/src/homestock_agent/extra.py").write_text("x = 2\n")

    result = push(pushed.repo, "main")

    assert result.returncode == 0, result.stdout
    assert "uncommitted changes" in result.stdout


def test_failing_unit_test_stops_the_push(pushed: Setup, monkeypatch: pytest.MonkeyPatch) -> None:
    without_stub = os.environ["PATH"].split(os.pathsep, 1)[1]
    monkeypatch.setenv("PATH", without_stub)
    git(pushed.repo, "switch", "--create", "topic")
    change(
        pushed.repo,
        "agent/tests/unit/test_red.py",
        'def test_red() -> None:\n    raise AssertionError("red on purpose")\n',
    )

    result = push(pushed.repo, "topic")

    assert result.returncode != 0
    assert "red on purpose" in result.stdout
    assert git(pushed.remote, "branch", "--list", "topic").stdout == ""
