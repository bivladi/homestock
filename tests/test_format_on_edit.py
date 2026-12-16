import json
import subprocess
import sys
from pathlib import Path

import pytest


def run_hook(repo: Path, stdin: str) -> int:
    script = repo / ".claude/hooks/format_on_edit.py"
    command = [sys.executable, str(script)]
    return subprocess.run(command, cwd=repo, input=stdin, encoding="utf-8").returncode


def edit(repo: Path, path: Path, content: str) -> str:
    """Write a file, run the hook as Claude Code would, and return the file's new content."""
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(content)
    event = {"tool_name": "Edit", "tool_input": {"file_path": str(path)}}
    assert run_hook(repo, json.dumps(event)) == 0
    return path.read_text()


def test_formats_a_python_file(repo_copy: Path) -> None:
    path = repo_copy / "agent/src/homestock_agent/two words.py"

    assert edit(repo_copy, path, "x=1\n") == "x = 1\n"


def test_formats_a_web_file(repo_copy: Path) -> None:
    subprocess.run(
        ["pnpm", "install", "--frozen-lockfile", "--prefer-offline", "--silent"],
        cwd=repo_copy / "web",
        check=True,
    )

    formatted = edit(repo_copy, repo_copy / "web/src/a.ts", "const a={b:1}\n")

    assert formatted == "const a = { b: 1 };\n"


@pytest.mark.parametrize("name", ["backend/src/A.java", "docs/note.md", "notes.txt"])
def test_leaves_java_and_other_files_alone(repo_copy: Path, name: str) -> None:
    content = "class  A{ }\n"

    assert edit(repo_copy, repo_copy / name, content) == content


def test_ignores_files_outside_the_repository(repo_copy: Path, tmp_path: Path) -> None:
    assert edit(repo_copy, tmp_path / "outside.py", "x=1\n") == "x=1\n"


def test_leaves_a_python_file_with_a_syntax_error_alone(repo_copy: Path) -> None:
    assert edit(repo_copy, repo_copy / "agent/broken.py", "def (:\n") == "def (:\n"


@pytest.mark.parametrize(
    "stdin",
    ["not json", "[]", "{}", '{"tool_input": null}', '{"tool_input": {"file_path": "gone.py"}}'],
)
def test_never_fails_on_bad_input(repo_copy: Path, stdin: str) -> None:
    assert run_hook(repo_copy, stdin) == 0
