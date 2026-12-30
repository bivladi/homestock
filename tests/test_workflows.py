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


def test_end_to_end_tests_run_on_every_pull_request() -> None:
    jobs = yaml.safe_load((WORKFLOWS / "ci.yml").read_text(encoding="utf-8"))["jobs"]

    commands = [step.get("run", "") for step in jobs["e2e"]["steps"]]
    assert "just lint-e2e test-e2e" in commands


def test_failed_browser_tests_leave_a_trace() -> None:
    jobs = yaml.safe_load((WORKFLOWS / "ci.yml").read_text(encoding="utf-8"))["jobs"]

    [upload] = [s for s in jobs["e2e"]["steps"] if "upload-artifact" in s.get("uses", "")]
    assert upload["if"] == "failure()"
    assert upload["with"]["path"] == "e2e/.output/"
    assert upload["with"]["include-hidden-files"] is True
    assert "e2e/.output/" in (ROOT / ".gitignore").read_text(encoding="utf-8").splitlines()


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
    """Every setting counts: several others would turn the review off and keep the job green."""
    job = yaml.safe_load((WORKFLOWS / "ci.yml").read_text(encoding="utf-8"))["jobs"]["dependencies"]
    [review] = [
        step
        for step in job["steps"]
        if step.get("uses", "").startswith("actions/dependency-review-action@")
    ]
    del review["name"], review["uses"]

    assert review == {
        "if": "github.event_name == 'pull_request'",
        "with": {
            "fail-on-severity": "moderate",
            "fail-on-scopes": "runtime, development, unknown",
        },
    }


def test_no_job_hides_a_failure() -> None:
    for path in sorted(WORKFLOWS.glob("*.y*ml")):
        for name, job in yaml.safe_load(path.read_text(encoding="utf-8"))["jobs"].items():
            hidden = [part for part in [job, *job["steps"]] if "continue-on-error" in part]
            assert hidden == [], f"{path.name}: {name}"


def test_java_libraries_are_reported_after_a_merge() -> None:
    path = WORKFLOWS / "dependency-submission.yml"
    workflow = yaml.safe_load(path.read_text(encoding="utf-8"))
    [report] = [
        step
        for step in workflow["jobs"]["java"]["steps"]
        if step.get("uses", "").startswith("gradle/actions/dependency-submission@")
    ]

    assert workflow[True] == {"push": {"branches": ["main"]}}
    # Names what to leave out, not what to report, so a new application is reported too.
    assert report["with"] == {
        "dependency-graph-exclude-projects": ":build-logic",
        "dependency-graph-include-configurations": "runtimeClasspath",
    }


def test_images_are_built_only_from_main() -> None:
    workflow = yaml.safe_load((WORKFLOWS / "images.yml").read_text(encoding="utf-8"))
    [job] = workflow["jobs"].values()
    pushed = [
        step["with"]
        for step in job["steps"]
        if step.get("uses", "").startswith("docker/build-push-action@")
    ]

    assert workflow[True] == {"push": {"branches": ["main"]}}
    assert workflow["permissions"] == {}
    assert job["permissions"] == {"contents": "read", "packages": "write"}
    # The full commit id only: a name such as "latest" would not say what runs on the server.
    assert sorted(step["tags"] for step in pushed) == [
        f"ghcr.io/bivladi/homestock-{name}:${{{{ github.sha }}}}"
        for name in ["agent", "backend", "bff", "web"]
    ]
    for step in pushed:
        assert step["push"] is True
        assert step["platforms"] == "linux/amd64,linux/arm64"


def test_only_known_workflows_may_write() -> None:
    """Code from a pull request must never run with write access."""
    may_write = {"dependency-submission.yml", "images.yml"}
    for path in sorted(WORKFLOWS.glob("*.y*ml")):
        workflow = yaml.safe_load(path.read_text(encoding="utf-8"))
        if path.name in may_write:
            assert list(workflow[True]) == ["push"], path.name
            continue
        # Without this block, the rights depend on a setting of the repository.
        assert workflow["permissions"] == {"contents": "read"}, path.name
        assert [name for name, job in workflow["jobs"].items() if "permissions" in job] == []
        # These two run with the rights of the main branch, even for a pull request from outside.
        assert not {"pull_request_target", "workflow_run"} & set(workflow[True]), path.name


def test_migrations_on_main_are_checked() -> None:
    jobs = yaml.safe_load((WORKFLOWS / "ci.yml").read_text(encoding="utf-8"))["jobs"]
    steps = jobs["tooling"]["steps"]

    checkout = next(step for step in steps if step.get("uses", "").startswith("actions/checkout@"))
    assert checkout["with"]["fetch-depth"] == 0
    check = next(step for step in steps if "check_migrations.py" in step.get("run", ""))
    # The base comes from an environment variable, never from an expression inside run.
    assert "${{" not in check["run"]
    assert '--base "$BASE"' in check["run"]
    assert "pull_request.base.sha" in check["env"]["BASE"]
    assert "event.before" in check["env"]["BASE"]
