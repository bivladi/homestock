"""Deploy a commit of main to the server, from this computer: `just deploy <commit>`.

docs/runbooks/server.md says what must exist first. When the new version does not become ready,
Helm puts the old one back. A failed first deployment stays, to be looked at.
"""

import json
import subprocess
import sys
import tarfile
import tempfile
from io import BytesIO
from pathlib import Path
from typing import Any, Optional

ROOT = Path(__file__).resolve().parent.parent
SETTINGS = ROOT / "deploy/cluster/server.yaml"
CONTEXT = "homestock-server"
REGISTRY = "ghcr.io/bivladi"
IMAGES = ["backend", "bff", "agent", "web"]
HELP = "docs/runbooks/server.md says what to do, under 'When a deployment fails'."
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


def check_nothing_is_halfway() -> None:
    # Only the last one counts: Helm keeps the entry that was cut off, also after going back.
    if any(entry["status"].startswith("pending") for entry in history()[-1:]):
        raise Refused(f"An earlier deployment was cut off, or still runs. {HELP}")


def commit_on_main(name: str) -> str:
    output("git", "fetch", "--quiet", "origin", "main")
    # What was just fetched is the main of GitHub, not a branch of this computer.
    main = output("git", "rev-parse", "FETCH_HEAD").decode().strip()
    if name in ("main", "origin/main"):
        # The branch of this computer may be behind what was merged.
        return main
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


def history() -> list[dict[str, Any]]:
    """Every deployment so far, the last one at the end."""
    if not json.loads(output("helm", "list", *TARGET, "--output=json")):
        return []
    found: list[dict[str, Any]] = json.loads(
        output("helm", "history", "homestock", *TARGET, "--output=json")
    )
    return found


def deployed_version() -> Optional[str]:
    """The last version that became ready, or None before the first one did."""
    deployed = [entry["revision"] for entry in history() if entry["status"] == "deployed"]
    if not deployed:
        return None
    revision = f"--revision={deployed[-1]}"
    values = output("helm", "get", "values", "homestock", *TARGET, revision, "--output=json")
    tag: str = json.loads(values)["images"]["tag"]
    return tag


def upgrade(chart: Path, commit: str, before: Optional[str]) -> None:
    command = [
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
        # The other way also waits for the certificate. That depends on DNS and Let's Encrypt, and
        # says nothing about the version.
        "--wait=legacy",
        "--timeout=10m",
    ]
    if before:
        # Not for the first one: Helm would delete it, and with it the way to find the cause.
        command.append("--rollback-on-failure")
    process = subprocess.Popen(command, stdout=subprocess.DEVNULL)
    while True:
        try:
            failed = process.wait() != 0
            break
        except KeyboardInterrupt:
            # Helm got it as well. Stopped halfway, it would block every later deployment.
            print("Stopping. Wait until Helm has cleaned up.", file=sys.stderr)
    if not failed:
        return
    if before and history()[-1]["status"] == "deployed":
        raise Refused(f"The new version did not start. {deployed_version()} is deployed again.")
    raise Refused(f"The new version did not start, and nothing took its place. {HELP}")


def main() -> int:
    if len(sys.argv) != 2:
        print("Usage: just deploy <commit>", file=sys.stderr)
        return 2
    try:
        check_server()
        commit = commit_on_main(sys.argv[1])
        check_images(commit)
        check_nothing_is_halfway()
        before = deployed_version()
        print(f"Running now: {before or 'nothing'}")
        print(f"Deploying:   {commit}", flush=True)
        # The chart belongs to the commit, like its images. The working folder may differ.
        with tempfile.TemporaryDirectory() as folder:
            archive = output("git", "archive", "--format=tar", commit, "deploy")
            with tarfile.open(fileobj=BytesIO(archive)) as files:
                files.extractall(folder, filter="data")
            upgrade(Path(folder) / "deploy/helm/homestock", commit, before)
        print("Done.")
    except Refused as refusal:
        print(refusal, file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
