import re
from pathlib import Path

import yaml
from conftest import ROOT

WORKFLOWS = ROOT / ".github/workflows"
PINNED = re.compile(r"[\w./-]+@[0-9a-f]{40} # v\d[\w.]*")


def github_yaml_files() -> list[Path]:
    return sorted([*(ROOT / ".github").rglob("*.yml"), *(ROOT / ".github").rglob("*.yaml")])


def test_actions_are_pinned() -> None:
    used = [
        line.split("uses:", 1)[1].strip()
        for path in github_yaml_files()
        for line in path.read_text(encoding="utf-8").splitlines()
        if re.match(r"\s*(- )?uses:", line)
    ]
    assert used

    not_pinned = [
        action for action in used if not action.startswith("./") and not PINNED.fullmatch(action)
    ]
    assert not_pinned == []


def test_final_job_waits_for_all_others() -> None:
    jobs = yaml.safe_load((WORKFLOWS / "ci.yml").read_text(encoding="utf-8"))["jobs"]

    assert sorted(jobs["ci"]["needs"]) == sorted(set(jobs) - {"ci"})


def test_every_job_always_runs() -> None:
    """Choosing jobs by changed files could hide a project that breaks another one."""
    workflow = yaml.safe_load((WORKFLOWS / "ci.yml").read_text(encoding="utf-8"))
    triggers = workflow[True]  # YAML reads the key `on` as true

    assert triggers == {"pull_request": None, "push": {"branches": ["main"]}}
    assert [name for name, job in workflow["jobs"].items() if "if" in job] == ["ci"]


def test_final_job_accepts_only_success() -> None:
    workflow = yaml.safe_load((WORKFLOWS / "ci.yml").read_text(encoding="utf-8"))
    condition = workflow["jobs"]["ci"]["steps"][0]["if"]

    for result in ["failure", "cancelled", "skipped"]:
        assert f"contains(needs.*.result, '{result}')" in condition
