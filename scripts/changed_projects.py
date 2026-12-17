"""Print the projects affected by the changes between two commits.

Used by the pre-push hook and by CI, so both follow the same rules.
"""

import argparse
import subprocess
from collections.abc import Iterable
from pathlib import Path, PurePosixPath
from typing import Optional

PROJECTS = ["java", "agent", "web", "tooling", "stack"]

# The first matching rule decides. A path without a rule selects every project,
# so a forgotten rule costs time instead of hiding a failure.
RULES = [
    # Other projects use the linters and formatters of these two.
    (("agent/pyproject.toml", "agent/uv.lock"), ["agent", "tooling", "stack"]),
    (("web/package.json", "web/pnpm-lock.yaml"), ["web", "tooling"]),
    (("web/.nvmrc", "web/.prettierrc.json"), ["web", "tooling"]),
    (("backend/", "bff/", "build-logic/", "gradle/"), ["java"]),
    (("build.gradle.kts", "settings.gradle.kts", "gradle.properties", "gradlew"), ["java"]),
    (("agent/",), ["agent"]),
    (("web/",), ["web"]),
    (("contracts/",), ["java", "web"]),
    (("deploy/",), ["stack"]),
    (("scripts/", "tests/", ".githooks/", ".claude/", "docs/adr/", "ruff.toml"), ["tooling"]),
    (("docs/", "README.md", "LICENSE"), []),
]
INSTRUCTION_FILES = {"AGENTS.md", "CLAUDE.md"}


def projects_for(paths: Iterable[str]) -> list[str]:
    selected = set()
    for path in paths:
        selected.update(_projects_for_path(path))
    return [project for project in PROJECTS if project in selected]


def _projects_for_path(path: str) -> list[str]:
    instructions = PurePosixPath(path).name in INSTRUCTION_FILES
    if instructions and "/" not in path:
        return ["tooling"]
    for prefixes, projects in RULES:
        if path.startswith(prefixes):
            return [*projects, "tooling"] if instructions else projects
    return PROJECTS


def changed_paths(base: str, head: str, root: Path) -> Optional[list[str]]:
    """Paths changed on head since it left base, or None when they cannot be compared."""
    result = subprocess.run(
        ["git", "diff", "--name-only", "--no-renames", "-z", f"{base}...{head}", "--"],
        cwd=root,
        capture_output=True,
        encoding="utf-8",
    )
    if result.returncode != 0:
        return None
    return [path for path in result.stdout.split("\0") if path]


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base", required=True)
    parser.add_argument("--head", default="HEAD")
    parser.add_argument("--format", choices=["plain", "github"], default="plain")
    args = parser.parse_args()

    paths = changed_paths(args.base, args.head, Path.cwd())
    projects = PROJECTS if paths is None else projects_for(paths)
    if args.format == "github":
        for project in PROJECTS:
            print(f"{project}={'true' if project in projects else 'false'}")
    else:
        print(" ".join(projects))


if __name__ == "__main__":
    main()
