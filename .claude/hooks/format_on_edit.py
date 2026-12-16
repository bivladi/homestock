"""Format a Python or web file after Claude Code edits it.

Claude Code passes the edit as JSON on standard input. This hook only helps, so it never reports
a failure: the commit hook and CI are what refuse badly formatted files. Java is left to them,
because starting Gradle after every edit is slow.
"""

import json
import subprocess
import sys
from pathlib import Path
from typing import Optional

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "scripts"))

from hooks.common import PRETTIER, RUFF, tool_env

ROOT = Path(__file__).resolve().parents[2]
WEB = ROOT / "web"
TIMEOUT_SECONDS = 20


def edited_file(event_json: str) -> Optional[Path]:
    """The edited file, or None when there is no such file inside this repository."""
    try:
        path = Path(json.loads(event_json)["tool_input"]["file_path"]).resolve()
    except (ValueError, KeyError, TypeError):
        return None
    return path if path.is_file() and ROOT in path.parents else None


def main() -> None:
    path = edited_file(sys.stdin.read())
    if path is None:
        return
    if path.suffix == ".py":
        command, folder = [*RUFF, "format", "--", str(path)], ROOT
    elif WEB in path.parents:
        command, folder = [*PRETTIER, "--write", "--ignore-unknown", "--", str(path)], WEB
    else:
        return
    try:
        subprocess.run(
            command,
            cwd=folder,
            env=tool_env(keep_git=False),
            stdin=subprocess.DEVNULL,
            capture_output=True,
            timeout=TIMEOUT_SECONDS,
        )
    except (OSError, subprocess.TimeoutExpired):
        return


if __name__ == "__main__":
    main()
