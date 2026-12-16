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


def projects_to_check(local_commit: str, remote_commit: str, root: Path) -> list[str]:
    """Projects changed by one pushed branch or tag."""
    bases = ["origin/main"] if is_missing(remote_commit) else [remote_commit, "origin/main"]
    for base in bases:
        paths = changed_paths(base, local_commit, root)
        if paths is not None:
            return projects_for(paths)
    return PROJECTS


def is_checked_out(commit: str, root: Path) -> bool:
    result = subprocess.run(
        ["git", "rev-parse", f"{commit}^{{commit}}", "HEAD"],
        cwd=root,
        capture_output=True,
        encoding="utf-8",
    )
    return result.returncode == 0 and len(set(result.stdout.split())) == 1


def has_uncommitted_changes(root: Path) -> bool:
    status = subprocess.run(
        ["git", "status", "--porcelain"], cwd=root, check=True, capture_output=True
    )
    return bool(status.stdout)


def main() -> int:
    root = repo_root()
    selected: set[str] = set()
    # Git writes one line for each pushed ref: local ref, local commit, remote ref, remote commit.
    for line in sys.stdin.read().splitlines():
        local_ref, local_commit, _, remote_commit = line.rsplit(" ", 3)
        if is_missing(local_commit):
            continue
        projects = projects_to_check(local_commit, remote_commit, root)
        if projects and not is_checked_out(local_commit, root):
            report(f"{local_ref} is not checked out, so its tests cannot run here.")
            report("Please check it out and push again.")
            return 1
        selected.update(projects)
    if not selected:
        return 0
    if has_uncommitted_changes(root):
        report("Warning: you have uncommitted changes. The checks include them, the push does not.")
    recipes = [
        recipe
        for name in PROJECTS
        if name in selected
        for recipe in (f"lint-{name}", f"test-fast-{name}")
    ]
    return 0 if run_check(Check("Checks before push", ["just", *recipes]), root) else 1


if __name__ == "__main__":
    sys.exit(main())
