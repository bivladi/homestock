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


def test_dependency_review_blocks_vulnerable_libraries() -> None:
    jobs = yaml.safe_load((WORKFLOWS / "ci.yml").read_text(encoding="utf-8"))["jobs"]
    [review] = [
        step
        for step in jobs["dependencies"]["steps"]
        if step.get("uses", "").startswith("actions/dependency-review-action@")
    ]

    assert review["with"]["fail-on-severity"] == "moderate"


def test_pull_requests_get_no_write_access() -> None:
    """Code from a pull request runs in these jobs, before anyone has reviewed it."""
    for path in sorted(WORKFLOWS.glob("*.y*ml")):
        workflow = yaml.safe_load(path.read_text(encoding="utf-8"))
        triggers = workflow[True]
        # This trigger runs for pull requests with the rights of the main branch.
        assert "pull_request_target" not in triggers, path.name
        if "pull_request" not in triggers:
            continue
        # Without this block, the rights depend on a setting of the repository.
        assert workflow["permissions"] == {"contents": "read"}, path.name
        assert [name for name, job in workflow["jobs"].items() if "permissions" in job] == []
