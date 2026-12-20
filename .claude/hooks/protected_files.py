"""Refuse Claude Code edits to generated code and to migrations that are already on main.

Claude Code passes the planned edit as JSON on standard input. Exit code 2 refuses it and shows
the reason to Claude. When the edit cannot be read, or git cannot say what is on main, the edit
is allowed: scripts/check_migrations.py in CI is the final check.
"""

import json
import subprocess
import sys
from pathlib import Path
from typing import Optional

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "scripts"))

from hooks.common import GENERATED_DIRS, MIGRATION_DIRS, tool_env

ROOT = Path(__file__).resolve().parents[2]


def edited_path(event_json: str) -> Optional[str]:
    """The edited file relative to the repository, or None when there is no such file in it."""
    try:
        tool_input = json.loads(event_json)["tool_input"]
        name = tool_input.get("file_path") or tool_input.get("notebook_path")
        path = (ROOT / name).resolve()
    except (ValueError, KeyError, TypeError, AttributeError):
        return None
    return path.relative_to(ROOT).as_posix() if ROOT in path.parents else None


def git_succeeds(*args: str) -> bool:
    result = subprocess.run(
        ["git", *args], cwd=ROOT, env=tool_env(keep_git=False), capture_output=True
    )
    return result.returncode == 0


def on_main(path: str) -> bool:
    """Whether main has the file. origin/main first, as it may be ahead of the local main."""
    for ref in ("origin/main", "main"):
        if git_succeeds("rev-parse", "--verify", "--quiet", f"{ref}^{{commit}}"):
            return git_succeeds("cat-file", "-e", f"{ref}:{path}")
    return False


def reason(path: str) -> Optional[str]:
    if path.startswith(GENERATED_DIRS):
        return (
            f"{path} is generated and rebuilt in every build. "
            "Change contracts/openapi.yaml, or the build that generates it, instead."
        )
    if path.startswith(MIGRATION_DIRS) and on_main(path):
        return (
            f"{path} is on main, so databases have already run it. "
            "Leave it as it is and add a new migration with the next version number."
        )
    return None


def main() -> None:
    path = edited_path(sys.stdin.read())
    if path is None:
        return
    refusal = reason(path)
    if refusal is not None:
        print(refusal, file=sys.stderr)
        sys.exit(2)


if __name__ == "__main__":
    main()
