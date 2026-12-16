import random
import string
import subprocess
from pathlib import Path
from typing import Optional

import pytest
from conftest import git
from hooks import common, pre_commit


def fake_secret() -> str:
    """Looks like a GitHub token. Built here, because written out it would trip our own scan."""
    letters = random.Random(7)
    return "ghp_" + "".join(letters.choices(string.ascii_letters + string.digits, k=36))


def commit(repo: Path, env: Optional[dict] = None) -> subprocess.CompletedProcess:
    git(repo, "add", "--all")
    return subprocess.run(
        ["git", "commit", "--message=change"],
        cwd=repo,
        env=env,
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        encoding="utf-8",
    )


def test_refuses_a_secret(repo_copy: Path) -> None:
    (repo_copy / "notes.txt").write_text(f'token = "{fake_secret()}"\n')

    result = commit(repo_copy)

    assert result.returncode != 0
    assert "gitleaks" in result.stdout
    assert fake_secret() not in result.stdout


@pytest.mark.parametrize("setting", ["color.ui", "color.diff"])
def test_refuses_a_secret_when_git_always_uses_colour(repo_copy: Path, setting: str) -> None:
    git(repo_copy, "config", setting, "always")
    (repo_copy / "notes.txt").write_text(f'token = "{fake_secret()}"\n')

    assert commit(repo_copy).returncode != 0


def test_refuses_a_badly_formatted_python_file(repo_copy: Path) -> None:
    (repo_copy / "agent/src/homestock_agent/bad.py").write_text("x=1\n")

    result = commit(repo_copy)

    assert result.returncode != 0
    assert "bad.py" in result.stdout
    assert "just format" in result.stdout


def test_accepts_clean_files_with_spaces_in_the_name(repo_copy: Path) -> None:
    (repo_copy / "scripts/two words.py").write_text("x = 1\n")
    (repo_copy / "two words.txt").write_text("hello\n")

    result = commit(repo_copy)

    assert result.returncode == 0, result.stdout


def test_accepts_a_deleted_file(repo_copy: Path) -> None:
    gone = repo_copy / "agent/gone.py"
    gone.write_text("x = 1\n")
    git(repo_copy, "add", "--all")
    git(repo_copy, "commit", "--no-verify", "--message=add")
    gone.unlink()

    result = commit(repo_copy)

    assert result.returncode == 0, result.stdout


def test_accepts_a_failing_unit_test(repo_copy: Path) -> None:
    (repo_copy / "agent/tests/unit/test_red.py").write_text(
        "def test_red() -> None:\n    raise AssertionError\n"
    )

    result = commit(repo_copy)

    assert result.returncode == 0, result.stdout


def test_works_with_a_short_path(repo_copy: Path) -> None:
    """Programs such as IDEs start hooks without the Homebrew folders in PATH."""
    (repo_copy / "notes.txt").write_text(f'token = "{fake_secret()}"\n')

    result = commit(repo_copy, env={"PATH": "/usr/bin:/bin", "HOME": str(Path.home())})

    assert result.returncode != 0
    assert "leaks found" in result.stdout


def test_refuses_when_gitleaks_is_missing(
    repo_copy: Path, monkeypatch: pytest.MonkeyPatch, capfd: pytest.CaptureFixture
) -> None:
    (repo_copy / "notes.txt").write_text("hello\n")
    git(repo_copy, "add", "--all")
    monkeypatch.setattr(common, "FALLBACK_FOLDERS", [])
    monkeypatch.setenv("PATH", "/usr/bin:/bin")
    monkeypatch.chdir(repo_copy)

    exit_code = pre_commit.main()

    assert exit_code != 0
    output = capfd.readouterr()
    assert "gitleaks is not installed" in output.out + output.err
    assert "just setup" in output.out + output.err


def test_java_files_use_spotless() -> None:
    checks = pre_commit.checks_for(["backend/src/A.java"])

    assert len(checks) == 1
    assert checks[0].command[:2] == ["./gradlew", "spotlessCheck"]


def test_web_files_use_prettier() -> None:
    checks = pre_commit.checks_for(["web/src/a b.ts"])

    assert len(checks) == 1
    assert "prettier" in checks[0].command
    assert checks[0].command[-1] == "src/a b.ts"


def test_other_files_need_no_format_check() -> None:
    assert pre_commit.checks_for(["docs/a.md", "LICENSE"]) == []
