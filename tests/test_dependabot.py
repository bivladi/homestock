"""A dependency file that Dependabot does not know about would silently grow old."""

from pathlib import Path, PurePosixPath

import yaml
from conftest import ROOT, git

# Files that declare dependencies -> Dependabot's name for that kind
FILES = {
    "settings.gradle.kts": "gradle",
    "uv.lock": "uv",
    "pnpm-lock.yaml": "npm",
    "compose.yaml": "docker-compose",
    "compose.*.yaml": "docker-compose",
    "action.yml": "github-actions",
    "action.yaml": "github-actions",
}


def updates() -> list[dict]:
    text = (ROOT / ".github/dependabot.yml").read_text(encoding="utf-8")
    return yaml.safe_load(text)["updates"]


def expected_folders(root: Path) -> set[tuple[str, str]]:
    expected = {("github-actions", "/")}  # also covers .github/workflows
    names = git(root, "ls-files", "-z", "--cached", "--others", "--exclude-standard").stdout
    for path in map(PurePosixPath, filter(None, names.split("\0"))):
        kind = next((kind for name, kind in FILES.items() if path.match(name)), None)
        if kind is None or not (root / path).is_file():
            continue
        # Dependabot finds builds included by the main Gradle build itself.
        if kind == "gradle" and path.parent.name == "build-logic":
            continue
        if kind == "github-actions" and "uses:" not in (root / path).read_text(encoding="utf-8"):
            continue
        expected.add((kind, "/" if path.parent.name == "" else f"/{path.parent}"))
    return expected


def test_every_dependency_file_is_covered() -> None:
    covered = {
        (update["package-ecosystem"], folder)
        for update in updates()
        for folder in update.get("directories") or [update["directory"]]
    }

    assert covered == expected_folders(ROOT)


def test_new_versions_wait_a_week() -> None:
    for update in updates():
        assert update["cooldown"] == {"default-days": 7}, update["package-ecosystem"]


def test_updates_that_would_break_are_ignored() -> None:
    ignored = {
        update["package-ecosystem"]: update["ignore"] for update in updates() if "ignore" in update
    }

    assert ignored == {
        "npm": [{"dependency-name": "typescript", "versions": [">=6.1"]}],
        "docker-compose": [
            {"dependency-name": "postgres", "update-types": ["version-update:semver-major"]}
        ],
    }
