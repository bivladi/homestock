"""`just deploy`, with a real Git repository and stand-ins for the programs that reach a server."""

import json
import os
import signal
import subprocess
import sys
import time
from dataclasses import dataclass
from pathlib import Path

import pytest
from conftest import ROOT, git

STAND_IN = """#!{python}
import json, os, signal, sys, time
from pathlib import Path
name, args = Path(sys.argv[0]).name, sys.argv[1:]
with open(os.environ["CALLS"], "a") as calls:
    print(json.dumps([name, *args]), file=calls)
if name == "kubectl":
    print(os.environ.get("CONTEXTS", "homestock-server\\nk3d-homestock"))
if name == "docker":
    sys.exit(any(args[-1].startswith(gone) for gone in os.environ.get("GONE", "?").split(",")))
if name == "helm" and args[0] == "list":
    print(json.dumps([{{"name": "homestock"}}] if "HISTORY" in os.environ else []))
if name == "helm" and args[0] == "history":
    # "deployed failed" are revisions 1 and 2. A finished upgrade adds one.
    states = os.environ["HISTORY"].split()
    if os.path.exists(os.environ["CALLS"] + ".chart"):
        states += [os.environ.get("AFTER", "deployed")]
    print(json.dumps([{{"revision": i, "status": s}} for i, s in enumerate(states, 1)]))
if name == "helm" and args[0] == "get":
    revision = [arg for arg in args if arg.startswith("--revision=")][0].split("=")[1]
    print(json.dumps({{"images": {{"tag": f"version-of-revision-{{revision}}"}}}}))
if name == "helm" and args[0] == "upgrade":
    chart = Path(args[2])
    Path(os.environ["CALLS"] + ".chart").write_text((chart / "Chart.yaml").read_text())
    if "SLOW" in os.environ:
        def undo(*_):
            time.sleep(1)
            Path(os.environ["CALLS"] + ".undone").touch()
            sys.exit(1)
        signal.signal(signal.SIGINT, undo)
        Path(os.environ["CALLS"] + ".started").touch()
        time.sleep(20)
    sys.exit(int(os.environ.get("BROKEN", "0")))
"""


@dataclass
class Deployment:
    repo: Path
    bin: Path
    calls: Path

    def start(self, commit: str, **environment: str) -> subprocess.Popen[str]:
        self.calls.write_text("")
        return subprocess.Popen(
            [sys.executable, str(self.repo / "scripts/deploy.py"), commit],
            env={
                **os.environ,
                "PATH": f"{self.bin}{os.pathsep}{os.environ['PATH']}",
                "CALLS": str(self.calls),
                **environment,
            },
            cwd=self.repo,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            encoding="utf-8",
            # A group of its own, so that a test can press Ctrl-C.
            start_new_session=True,
        )

    def run(self, commit: str, **environment: str) -> subprocess.CompletedProcess[str]:
        process = self.start(commit, **environment)
        out, err = process.communicate()
        return subprocess.CompletedProcess(process.args, process.returncode, out, err)

    def called(self, program: str) -> list[list[str]]:
        calls = [json.loads(line) for line in self.calls.read_text().splitlines()]
        return [call[1:] for call in calls if call[0] == program]

    def upgrades(self) -> list[list[str]]:
        return [call for call in self.called("helm") if call[0] == "upgrade"]

    def commit(self, chart: str) -> str:
        (self.repo / "deploy/helm/homestock/Chart.yaml").write_text(chart)
        git(self.repo, "add", "--all")
        git(self.repo, "commit", "--quiet", "--message", "test")
        return git(self.repo, "rev-parse", "HEAD").stdout.strip()


@pytest.fixture
def deployment(tmp_path: Path) -> Deployment:
    """A repository whose `main` has been pushed, on a computer that may deploy."""
    origin, repo, programs = tmp_path / "origin.git", tmp_path / "repo", tmp_path / "bin"
    git(tmp_path, "init", "--quiet", "--bare", "--initial-branch=main", str(origin))
    git(tmp_path, "clone", "--quiet", str(origin), str(repo))
    git(repo, "switch", "--quiet", "--create", "main")
    git(repo, "config", "user.name", "Test")
    git(repo, "config", "user.email", "test@example.com")
    git(repo, "config", "commit.gpgsign", "false")
    for folder in ["scripts", "deploy/helm/homestock", "deploy/cluster"]:
        (repo / folder).mkdir(parents=True)
    (repo / "scripts/deploy.py").write_text((ROOT / "scripts/deploy.py").read_text())
    (repo / ".gitignore").write_text("deploy/cluster/server.yaml\n")
    programs.mkdir()
    for name in ["helm", "kubectl", "docker"]:
        (programs / name).write_text(STAND_IN.format(python=sys.executable))
        (programs / name).chmod(0o755)
    made = Deployment(repo, programs, tmp_path / "calls")
    made.commit("version 1")
    git(repo, "push", "--quiet", "origin", "main")
    (repo / "deploy/cluster/server.yaml").write_text("url: https://homestock.example.org\n")
    return made


def test_a_commit_of_main_is_deployed(deployment: Deployment) -> None:
    head = git(deployment.repo, "rev-parse", "HEAD").stdout.strip()

    result = deployment.run(head[:8], HISTORY="superseded deployed")

    assert result.returncode == 0, result.stderr
    [upgrade] = deployment.upgrades()
    assert f"--set=images.tag={head}" in upgrade
    assert "--rollback-on-failure" in upgrade
    settings = deployment.repo.resolve() / "deploy/cluster/server.yaml"
    assert f"--values={settings}" in upgrade
    assert "Running now: version-of-revision-2" in result.stdout
    assert head in result.stdout


def test_every_call_names_the_server(deployment: Deployment) -> None:
    deployment.run("main", HISTORY="deployed")

    assert {call[0] for call in deployment.called("helm")} == {"list", "history", "get", "upgrade"}
    for call in deployment.called("helm"):
        assert "--kube-context=homestock-server" in call
        assert "--namespace=homestock" in call
    assert deployment.called("kubectl") == [["config", "get-contexts", "--output=name"]]


def test_the_first_deployment_replaces_nothing(deployment: Deployment) -> None:
    result = deployment.run("main")

    assert result.returncode == 0, result.stderr
    assert "Running now: nothing" in result.stdout


def test_main_is_the_one_on_github(deployment: Deployment) -> None:
    """Merged on GitHub, but not pulled yet: the local `main` is behind."""
    merged = deployment.commit("version 2")
    git(deployment.repo, "push", "--quiet", "origin", "main")
    git(deployment.repo, "reset", "--quiet", "--hard", "HEAD~1")

    for name in ["main", "origin/main"]:
        assert deployment.run(name).returncode == 0
        [upgrade] = deployment.upgrades()
        assert f"--set=images.tag={merged}" in upgrade


def test_a_waiting_certificate_does_not_undo_a_deployment(deployment: Deployment) -> None:
    """The default way of waiting includes certificates, which depend on DNS."""
    deployment.run("main", HISTORY="deployed")

    [upgrade] = deployment.upgrades()
    assert "--wait=legacy" in upgrade


def test_the_chart_is_the_one_of_the_commit(deployment: Deployment) -> None:
    """Not what lies in the working folder, which may belong to other work."""
    (deployment.repo / "deploy/helm/homestock/Chart.yaml").write_text("not committed")

    assert deployment.run("main").returncode == 0
    assert "version 1" in Path(f"{deployment.calls}.chart").read_text()


def refused(deployment: Deployment, reason: str, commit: str = "main", **environment: str) -> None:
    result = deployment.run(commit, **environment)

    assert result.returncode == 1
    assert reason in result.stderr
    assert "Traceback" not in result.stderr
    assert deployment.upgrades() == []


def test_a_commit_that_is_not_on_main_is_refused(deployment: Deployment) -> None:
    refused(deployment, "not on main", commit=deployment.commit("not pushed"))


def test_an_unknown_commit_is_refused(deployment: Deployment) -> None:
    refused(deployment, "no commit", commit="deadbeef")
    # Would be read as an option of git.
    refused(deployment, "no commit", commit="--help-me")


def test_a_missing_context_is_refused(deployment: Deployment) -> None:
    refused(deployment, "homestock-server", CONTEXTS="k3d-homestock\nhomestock-server-old")


def test_missing_settings_are_refused(deployment: Deployment) -> None:
    (deployment.repo / "deploy/cluster/server.yaml").unlink()
    refused(deployment, "deploy/cluster/server.yaml")


def test_missing_images_are_refused(deployment: Deployment) -> None:
    refused(deployment, "homestock-web", GONE="ghcr.io/bivladi/homestock-web")


def test_a_version_that_does_not_start_is_an_error(deployment: Deployment) -> None:
    result = deployment.run("main", HISTORY="deployed failed", BROKEN="1")

    assert result.returncode == 1
    assert "did not start" in result.stderr
    assert "version-of-revision-3 is deployed again" in result.stderr
    assert "Traceback" not in result.stderr


def test_a_failed_first_deployment_stays_to_be_looked_at(deployment: Deployment) -> None:
    for history in [{}, {"HISTORY": "failed"}]:
        result = deployment.run("main", BROKEN="1", AFTER="failed", **history)

        assert result.returncode == 1
        [upgrade] = deployment.upgrades()
        assert "--rollback-on-failure" not in upgrade
        assert "again" not in result.stderr
        assert "docs/runbooks/server.md" in result.stderr


def test_a_way_back_that_failed_is_not_called_a_success(deployment: Deployment) -> None:
    result = deployment.run("main", HISTORY="deployed", BROKEN="1", AFTER="failed")

    assert result.returncode == 1
    assert "again" not in result.stderr
    assert "docs/runbooks/server.md" in result.stderr


def test_after_an_interrupted_deployment_the_way_out_is_named(deployment: Deployment) -> None:
    refused(deployment, "docs/runbooks/server.md", HISTORY="deployed pending-upgrade")
    refused(deployment, "docs/runbooks/server.md", HISTORY="pending-install")


def test_deploying_works_again_after_the_way_out(deployment: Deployment) -> None:
    """Helm never removes the entry that was cut off."""
    result = deployment.run("main", HISTORY="superseded pending-upgrade deployed")

    assert result.returncode == 0, result.stderr


def test_ctrl_c_lets_helm_put_the_old_version_back(deployment: Deployment) -> None:
    process = deployment.start("main", HISTORY="deployed", SLOW="yes")
    while not Path(f"{deployment.calls}.started").exists():
        assert process.poll() is None
        time.sleep(0.05)
    os.killpg(process.pid, signal.SIGINT)
    _, err = process.communicate(timeout=15)

    assert Path(f"{deployment.calls}.undone").exists()
    assert process.returncode == 1
    assert "Traceback" not in err
