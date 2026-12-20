"""The Claude Code hook that refuses edits to generated code and to migrations on main."""

import json
import subprocess
import sys
from pathlib import Path

import pytest
from conftest import git

MIGRATIONS = "backend/src/main/resources/db/migration"


def run_hook(repo: Path, stdin: str) -> subprocess.CompletedProcess:
    script = repo / ".claude/hooks/protected_files.py"
    return subprocess.run(
        [sys.executable, str(script)], cwd=repo, input=stdin, capture_output=True, encoding="utf-8"
    )


def edit(repo: Path, path: str, tool: str = "Edit") -> subprocess.CompletedProcess:
    key = "notebook_path" if tool == "NotebookEdit" else "file_path"
    event = {
        "hook_event_name": "PreToolUse",
        "tool_name": tool,
        "tool_input": {key: str(repo / path)},
    }
    return run_hook(repo, json.dumps(event))


@pytest.mark.parametrize("tool", ["Edit", "Write", "MultiEdit"])
def test_refuses_editing_a_migration_on_main(repo_copy: Path, tool: str) -> None:
    result = edit(repo_copy, f"{MIGRATIONS}/V1__app_user.sql", tool)

    assert result.returncode == 2
    assert "add a new migration" in result.stderr


def test_allows_a_new_migration(repo_copy: Path) -> None:
    assert edit(repo_copy, f"{MIGRATIONS}/V99__new.sql").returncode == 0


def test_allows_a_migration_only_on_this_branch(repo_copy: Path) -> None:
    git(repo_copy, "switch", "--create", "feature")
    path = repo_copy / MIGRATIONS / "V99__new.sql"
    path.write_text("select 1;\n")
    git(repo_copy, "add", "--all")
    git(repo_copy, "commit", "--no-verify", "--message=new migration")

    assert edit(repo_copy, f"{MIGRATIONS}/V99__new.sql").returncode == 0


def test_prefers_origin_main(repo_copy: Path, tmp_path: Path) -> None:
    """A migration merged on GitHub is protected even before the local main is updated."""
    origin = tmp_path / "origin"
    git(tmp_path, "clone", "--quiet", str(repo_copy), str(origin))
    (origin / MIGRATIONS / "V99__merged.sql").write_text("select 1;\n")
    git(origin, "add", "--all")
    git(origin, "-c", "user.name=T", "-c", "user.email=t@example.com", "commit", "-m", "merged")
    git(repo_copy, "remote", "add", "origin", str(origin))
    git(repo_copy, "fetch", "--quiet", "origin")
    (repo_copy / MIGRATIONS / "V99__merged.sql").write_text("select 1;\n")

    assert edit(repo_copy, f"{MIGRATIONS}/V99__merged.sql").returncode == 2


@pytest.mark.parametrize(
    "path",
    ["web/src/generated/api.ts", "backend/build/generated/openapi/dev/A.java", "bff/build/x.java"],
)
def test_refuses_editing_generated_code(repo_copy: Path, path: str) -> None:
    result = edit(repo_copy, path, "Write")

    assert result.returncode == 2
    assert "contracts/openapi.yaml" in result.stderr


def test_refuses_a_notebook_in_a_protected_folder(repo_copy: Path) -> None:
    result = edit(repo_copy, "web/src/generated/a.ipynb", "NotebookEdit")

    assert result.returncode == 2
    assert "generated" in result.stderr


@pytest.mark.parametrize(
    "path", ["backend/src/main/java/A.java", "contracts/openapi.yaml", "web/src/generatedx.ts"]
)
def test_allows_other_files(repo_copy: Path, path: str) -> None:
    assert edit(repo_copy, path).returncode == 0


@pytest.mark.parametrize(
    "stdin",
    ["not json", "[]", "{}", '{"tool_input": null}', '{"tool_input": {"file_path": 3}}'],
)
def test_allows_what_it_cannot_read(repo_copy: Path, stdin: str) -> None:
    assert run_hook(repo_copy, stdin).returncode == 0


def test_allows_a_path_outside_the_repository(repo_copy: Path, tmp_path: Path) -> None:
    event = {"tool_name": "Edit", "tool_input": {"file_path": str(tmp_path / "V1__app_user.sql")}}

    assert run_hook(repo_copy, json.dumps(event)).returncode == 0


def test_allows_the_edit_when_git_cannot_answer(repo_copy: Path) -> None:
    """Without a main branch there is nothing to compare with. CI is the final check."""
    git(repo_copy, "branch", "--move", "main", "other")

    assert edit(repo_copy, f"{MIGRATIONS}/V1__app_user.sql").returncode == 0


def test_claude_code_runs_it_before_every_edit() -> None:
    from conftest import ROOT

    settings = json.loads((ROOT / ".claude/settings.json").read_text(encoding="utf-8"))
    entries = settings["hooks"]["PreToolUse"]

    assert any(
        entry["matcher"] == "Edit|Write|MultiEdit|NotebookEdit"
        and any("protected_files.py" in hook["command"] for hook in entry["hooks"])
        for entry in entries
    )
