"""Helpers shared by the git hooks."""

import os
import shutil
import subprocess
import sys
from pathlib import Path
from typing import NamedTuple

# Programs such as IDEs start hooks with a short PATH that misses these folders.
FALLBACK_FOLDERS = ["/opt/homebrew/bin", "/usr/local/bin", str(Path.home() / ".local/bin")]

# Flyway runs each migration once. Changing one that a database has already run breaks that
# database, so migrations on main are never changed: a new migration fixes an old one.
MIGRATION_DIRS = (
    "backend/src/main/resources/db/migration/",
    "bff/src/main/resources/db/migration/",
)
# Rebuilt from contracts/openapi.yaml in every build. Change the contract instead.
GENERATED_DIRS = ("backend/build/", "bff/build/", "web/src/generated/")

RUFF = ["uv", "run", "--quiet", "--frozen", "--project", "agent", "ruff"]  # run in the root
PRETTIER = ["pnpm", "exec", "prettier"]  # run in web/


class Check(NamedTuple):
    name: str
    command: list[str]
    folder: str = "."
    keep_git: bool = False


def repo_root() -> Path:
    result = subprocess.run(
        ["git", "rev-parse", "--show-toplevel"], check=True, capture_output=True, encoding="utf-8"
    )
    return Path(result.stdout.rstrip("\n"))


def tool_env(keep_git: bool) -> dict[str, str]:
    """Environment for a tool started by a hook.

    Git sets variables such as GIT_DIR for its hooks. A tool that runs git itself, like our
    tests, would then change this repository instead of its own, so they are removed by default.
    """
    env = {
        name: value for name, value in os.environ.items() if keep_git or not name.startswith("GIT_")
    }
    folders = [folder for folder in env.get("PATH", "").split(os.pathsep) if folder]
    env["PATH"] = os.pathsep.join([*folders, *(f for f in FALLBACK_FOLDERS if f not in folders)])
    return env


def without_colour(env: dict[str, str]) -> dict[str, str]:
    """Make git print plain text. With colour always on, gitleaks finds nothing in its output."""
    count = int(env.get("GIT_CONFIG_COUNT") or 0)
    result = {**env, "GIT_CONFIG_COUNT": str(count + 2)}
    for index, name in enumerate(["color.ui", "color.diff"], start=count):
        result[f"GIT_CONFIG_KEY_{index}"] = name
        result[f"GIT_CONFIG_VALUE_{index}"] = "false"
    return result


def run_check(check: Check, root: Path) -> bool:
    env = tool_env(check.keep_git)
    if check.keep_git:
        env = without_colour(env)
    folder = root / check.folder
    program = check.command[0]
    if not program.startswith("./") and shutil.which(program, path=env["PATH"]) is None:
        report(f"{check.name}: {program} is not installed. Run `just setup` to see what is missing")
        return False
    if subprocess.run(check.command, cwd=folder, env=env, stdin=subprocess.DEVNULL).returncode:
        report(f"{check.name}: failed")
        return False
    return True


def report(message: str) -> None:
    print(message, file=sys.stderr, flush=True)
