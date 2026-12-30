"""Deploy a commit of main to the server, from this computer: `just deploy <commit>`.

docs/runbooks/server.md says what must exist first. When the new version does not become ready,
Helm puts the old one back.
"""

import json
import subprocess
import sys
import tarfile
import tempfile
from io import BytesIO
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SETTINGS = ROOT / "deploy/cluster/server.yaml"
CONTEXT = "homestock-server"
REGISTRY = "ghcr.io/bivladi"
IMAGES = ["backend", "bff", "agent", "web"]
TARGET = [f"--kube-context={CONTEXT}", "--namespace=homestock"]


class Refused(Exception):
    pass


def run(*command: str) -> "subprocess.CompletedProcess[bytes]":
    return subprocess.run(command, cwd=ROOT, capture_output=True)


def output(*command: str) -> bytes:
    result = run(*command)
    if result.returncode != 0:
        raise Refused(f"{' '.join(command[:2])} failed: {result.stderr.decode().strip()}")
    return result.stdout


def commit_on_main(name: str) -> str:
    output("git", "fetch", "--quiet", "origin", "main")
    # What was just fetched is the main of GitHub, not a branch of this computer.
    main = output("git", "rev-parse", "FETCH_HEAD").decode().strip()
    found = run("git", "rev-parse", "--verify", "--quiet", "--end-of-options", f"{name}^{{commit}}")
    if found.returncode != 0:
        raise Refused(f"There is no commit {name}.")
    commit = found.stdout.decode().strip()
    if run("git", "merge-base", "--is-ancestor", commit, main).returncode != 0:
        raise Refused(f"{commit} is not on main. Only what was reviewed and merged is deployed.")
    return commit


def check_server() -> None:
    if not SETTINGS.exists():
        raise Refused(f"{SETTINGS.relative_to(ROOT)} is missing. docs/runbooks/server.md says how.")
    contexts = output("kubectl", "config", "get-contexts", "--output=name").decode().split()
    if CONTEXT not in contexts:
        raise Refused(f"kubectl knows no context {CONTEXT}. docs/runbooks/server.md says how.")


def check_images(commit: str) -> None:
    for name in IMAGES:
        image = f"{REGISTRY}/homestock-{name}:{commit}"
        if run("docker", "manifest", "inspect", image).returncode != 0:
            raise Refused(f"There is no image {image}. Has the workflow Images finished?")


def running_version() -> str:
    releases = json.loads(output("helm", "list", *TARGET, "--output=json"))
    if "homestock" not in [release["name"] for release in releases]:
        return "nothing"
    values = json.loads(output("helm", "get", "values", "homestock", *TARGET, "--output=json"))
    tag: str = values["images"]["tag"]
    return tag


def upgrade(chart: Path, commit: str) -> None:
    result = subprocess.run(
        [
            "helm",
            "upgrade",
            "homestock",
            str(chart),
            *TARGET,
            "--install",
            f"--values={SETTINGS}",
            f"--set=images.tag={commit}",
            # What somebody changed by hand is put back, instead of stopping the update.
            "--force-conflicts",
            "--rollback-on-failure",
            "--timeout=10m",
        ],
        stdout=subprocess.DEVNULL,
    )
    if result.returncode != 0:
        raise Refused("The new version did not start. The one before it runs again, if any.")


def main() -> int:
    if len(sys.argv) != 2:
        print("Usage: just deploy <commit>", file=sys.stderr)
        return 2
    try:
        check_server()
        commit = commit_on_main(sys.argv[1])
        check_images(commit)
        print(f"Running now: {running_version()}")
        print(f"Deploying:   {commit}", flush=True)
        # The chart belongs to the commit, like its images. The working folder may differ.
        with tempfile.TemporaryDirectory() as folder:
            archive = output("git", "archive", "--format=tar", commit, "deploy")
            with tarfile.open(fileobj=BytesIO(archive)) as files:
                files.extractall(folder, filter="data")
            upgrade(Path(folder) / "deploy/helm/homestock", commit)
        print("Done.")
    except Refused as refusal:
        print(refusal, file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
