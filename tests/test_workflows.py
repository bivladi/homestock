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
