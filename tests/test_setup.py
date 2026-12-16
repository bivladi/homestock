import shutil
import subprocess
from pathlib import Path

from conftest import git


def test_tests_ignore_the_personal_git_settings(repo_copy: Path) -> None:
    """Otherwise settings such as commit signing would break them."""
    assert git(repo_copy, "config", "--global", "--list").stdout == ""


def test_setup_enables_the_hooks_even_when_a_tool_is_missing(
    repo_copy: Path, tmp_path: Path
) -> None:
    git(repo_copy, "config", "--unset", "core.hooksPath")
    only_just = tmp_path / "bin"
    only_just.mkdir()
    just = shutil.which("just")
    assert just
    (only_just / "just").symlink_to(just)

    result = subprocess.run(
        ["just", "setup"],
        cwd=repo_copy,
        env={"PATH": f"{only_just}:/usr/bin:/bin", "HOME": str(tmp_path)},
        capture_output=True,
        encoding="utf-8",
    )

    assert result.returncode != 0
    assert "Missing tools" in result.stderr
    assert git(repo_copy, "config", "core.hooksPath").stdout == ".githooks\n"
