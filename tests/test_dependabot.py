"""A dependency file that Dependabot does not know about would silently grow old."""

from pathlib import Path, PurePosixPath

import tomllib
import yaml
from conftest import ROOT, git

# Files that declare dependencies -> Dependabot's name for that kind
FILES = {
    "settings.gradle.kts": "gradle",
    "uv.lock": "uv",
    "requirements*.txt": "pip",
    "pnpm-lock.yaml": "npm",
    "package-lock.json": "npm",
    "yarn.lock": "npm",
    "Dockerfile*": "docker",
    "*.Dockerfile": "docker",
    "*compose*.yaml": "docker-compose",
    "*compose*.yml": "docker-compose",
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
        # A link, such as those of the Helm chart. The file itself is covered.
        if (root / path).is_symlink():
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
        # The builds use Java 25 and Python 3.13; the images must match them.
        "docker": [
            {"dependency-name": "eclipse-temurin", "versions": [">=26"]},
            {"dependency-name": "python", "versions": [">=3.14"]},
        ],
    }


def test_gradle_plugins_are_listed_as_plugins() -> None:
    """Dependabot searches the plugin portal only for these, so others would never be updated."""
    catalog = tomllib.loads((ROOT / "gradle/libs.versions.toml").read_text(encoding="utf-8"))
    modules = [library["module"] for library in catalog["libraries"].values()]

    assert [module for module in modules if module.endswith(".gradle.plugin")] == []
    assert {"net.ltgt.errorprone", "net.ltgt.nullaway"} <= {
        plugin["id"] for plugin in catalog["plugins"].values()
    }
