"""Refuse a push when lint or unit tests fail in a project it changes."""

import subprocess
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))

from changed_projects import PROJECTS, changed_paths, projects_for

from hooks.common import Check, repo_root, report, run_check


def is_missing(commit: str) -> bool:
    """Git writes zeros for a branch that does not exist on one of the two sides."""
    return set(commit) == {"0"}


def projects_to_check(lines: list[str], root: Path) -> list[str]:
    """Projects changed by the pushed refs, which git lists on standard input."""
    paths: set[str] = set()
    for line in lines:
        _, local_commit, _, remote_commit = line.split()
        if is_missing(local_commit):
            continue
        bases = ["origin/main"] if is_missing(remote_commit) else [remote_commit, "origin/main"]
        compared = (changed_paths(base, local_commit, root) for base in bases)
        changed = next((result for result in compared if result is not None), None)
        if changed is None:
            return PROJECTS
        paths.update(changed)
    return projects_for(paths)


def has_uncommitted_changes(root: Path) -> bool:
    status = subprocess.run(
        ["git", "status", "--porcelain"], cwd=root, check=True, capture_output=True
    )
    return bool(status.stdout)


def main() -> int:
    root = repo_root()
    projects = projects_to_check(sys.stdin.read().splitlines(), root)
    if not projects:
        return 0
    if has_uncommitted_changes(root):
        report("Warning: you have uncommitted changes. The checks include them, the push does not.")
    recipes = [recipe for name in projects for recipe in (f"lint-{name}", f"test-fast-{name}")]
    return 0 if run_check(Check("Checks before push", ["just", *recipes]), root) else 1


if __name__ == "__main__":
    sys.exit(main())
