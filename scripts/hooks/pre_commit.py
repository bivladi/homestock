"""Refuse a commit that contains secrets or badly formatted files.

Tests do not run here but before a push, so a failing test can be committed before the code
that makes it pass. Format checks read the working copy; CI checks the committed version.
"""

import subprocess
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))

from hooks.common import Check, repo_root, report, run_check

SECRETS = Check(
    "Secret scan (gitleaks)",
    ["gitleaks", "git", "--pre-commit", "--staged", "--redact", "--no-banner", "--verbose"],
    # `git commit <file>` prepares a temporary index, which gitleaks finds through GIT_INDEX_FILE.
    keep_git=True,
)


def staged_files(root: Path) -> list[str]:
    result = subprocess.run(
        ["git", "diff", "--cached", "--name-only", "--no-renames", "--diff-filter=d", "-z"],
        cwd=root,
        check=True,
        capture_output=True,
        encoding="utf-8",
    )
    return [path for path in result.stdout.split("\0") if path]


def checks_for(paths: list[str]) -> list[Check]:
    checks = []
    if any(path.endswith((".java", ".kts")) for path in paths):
        checks.append(Check("Java format (Spotless)", ["./gradlew", "spotlessCheck", "--quiet"]))
    python = [path for path in paths if path.endswith(".py")]
    if python:
        ruff = ["uv", "run", "--quiet", "--frozen", "--project", "agent", "ruff"]
        checks.append(Check("Python format (ruff)", [*ruff, "format", "--check", "--", *python]))
    web = [path[len("web/") :] for path in paths if path.startswith("web/")]
    if web:
        prettier = ["pnpm", "exec", "prettier", "--check", "--ignore-unknown", "--"]
        checks.append(Check("Web format (Prettier)", [*prettier, *web], folder="web"))
    return checks


def main() -> int:
    root = repo_root()
    secrets_ok = run_check(SECRETS, root)
    formats_ok = [run_check(check, root) for check in checks_for(staged_files(root))]
    if not all(formats_ok):
        report("Run `just format`, then stage the result.")
    return 0 if secrets_ok and all(formats_ok) else 1


if __name__ == "__main__":
    sys.exit(main())
