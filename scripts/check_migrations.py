"""Fail when a branch changes, renames or deletes a migration that is on the base branch.

Flyway runs each migration once, so a database that has run the old version would no longer
match. A new migration fixes an old one. CI runs this for every pull request and push to main.
"""

import argparse
import subprocess
import sys

from hooks.common import MIGRATION_DIRS


def changed_migrations(base: str) -> list[str]:
    """Migrations on the base that the commits since the base changed, renamed or deleted."""
    result = subprocess.run(
        ["git", "diff", "--name-status", "--find-renames", f"{base}...HEAD", "--", *MIGRATION_DIRS],
        check=True,
        capture_output=True,
        encoding="utf-8",
    )
    paths = []
    for line in result.stdout.splitlines():
        status, old_path, *_ = line.split("\t")
        # A: a new migration. Every other status touches one that the base already has.
        if not status.startswith("A"):
            paths.append(old_path)
    return paths


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base", required=True, help="the commit the branch is compared with")
    base = parser.parse_args().base
    paths = changed_migrations(base)
    for path in paths:
        print(f"{path} is on {base} and must not change. Add a new migration instead.")
    return 1 if paths else 0


if __name__ == "__main__":
    sys.exit(main())
