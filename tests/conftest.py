"""Shared fixtures for the tests of scripts, hooks, docs and workflows."""

import os
import shutil
import subprocess
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parent.parent


def git(repo: Path, *args: str, check: bool = True) -> subprocess.CompletedProcess:
    return subprocess.run(
        ["git", *args], cwd=repo, check=check, capture_output=True, encoding="utf-8"
    )


@pytest.fixture(autouse=True)
def clean_git_env(monkeypatch: pytest.MonkeyPatch) -> None:
    """Git sets GIT_DIR and others inside hooks. Tests must never reach the real repository."""
    for name in list(os.environ):
        if name.startswith("GIT_"):
            monkeypatch.delenv(name)
    # Personal settings, such as commit signing, must not change the results either.
    monkeypatch.setenv("GIT_CONFIG_GLOBAL", os.devnull)
    monkeypatch.setenv("GIT_CONFIG_NOSYSTEM", "1")


@pytest.fixture
def repo_copy(tmp_path: Path) -> Path:
    """A separate git repository with the current project files, hooks enabled, one commit."""
    files = git(ROOT, "ls-files", "-z", "--cached", "--others", "--exclude-standard").stdout
    repo = tmp_path / "repo"
    for name in filter(None, files.split("\0")):
        source = ROOT / name
        if source.is_file():
            target = repo / name
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(source, target)

    git(repo, "init", "--initial-branch=main")
    git(repo, "config", "user.name", "Test")
    git(repo, "config", "user.email", "test@example.com")
    # Otherwise the first commit starts a cleanup in the background, which breaks a clone.
    git(repo, "config", "maintenance.auto", "false")
    git(repo, "add", "--all")
    git(repo, "commit", "--no-verify", "--message=base")
    git(repo, "config", "core.hooksPath", ".githooks")
    return repo
