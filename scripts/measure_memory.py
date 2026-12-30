"""Measure how much memory a cluster uses, on this computer or on the server.

Prints a Markdown table. Fails when something was restarted or killed meanwhile, because then the
numbers are too low. Memory is what Kubernetes counts: files that were cached and not read again
are left out.
"""

import argparse
import json
import statistics
import subprocess
import sys
import time
from dataclasses import dataclass, field
from typing import Any

MIB = 1024 * 1024
EVERY = 5  # seconds


@dataclass(frozen=True)
class Sample:
    node: int
    pods: dict[str, int] = field(default_factory=dict)


def read_sample(summary: dict[str, Any]) -> Sample:
    """From the answer of the kubelet, /stats/summary."""
    return Sample(
        node=summary["node"]["memory"]["workingSetBytes"],
        pods={
            f"{pod['podRef']['namespace']}/{pod['podRef']['name']}": sum(
                container.get("memory", {}).get("workingSetBytes", 0)
                for container in pod.get("containers", [])
            )
            for pod in summary["pods"]
        },
    )


def table(samples: list[Sample]) -> str:
    if not samples:
        raise ValueError("no sample")

    def row(name: str, sizes: list[int], mark: str = "") -> str:
        usual, highest = round(statistics.median(sizes) / MIB), round(max(sizes) / MIB)
        return f"| {mark}{name}{mark} | {mark}{usual}{mark} | {mark}{highest}{mark} |"

    names = sorted({name for sample in samples for name in sample.pods})
    return "\n".join(
        [
            "| Pod | Usual, MiB | Highest, MiB |",
            "|---|---|---|",
            *(row(n, [s.pods[n] for s in samples if n in s.pods]) for n in names),
            row("Whole server", [sample.node for sample in samples], "**"),
        ]
    )


def crashes(before: dict[str, Any], after: dict[str, Any]) -> list[str]:
    """What restarted or failed between two answers of `kubectl get pods`."""

    def name(pod: dict[str, Any]) -> str:
        return f"{pod['metadata']['namespace']}/{pod['metadata']['name']}"

    def containers(pod: dict[str, Any]) -> list[dict[str, Any]]:
        found: list[dict[str, Any]] = pod["status"].get("containerStatuses", [])
        return found

    known = {
        name(pod): (pod["status"]["phase"], sum(c["restartCount"] for c in containers(pod)))
        for pod in before["items"]
    }
    found = []
    for pod in after["items"]:
        phase, restarts = known.get(name(pod), ("", 0))
        if sum(c["restartCount"] for c in containers(pod)) > restarts:
            reasons = {
                c.get("lastState", {}).get("terminated", {}).get("reason", "unknown")
                for c in containers(pod)
                if c["restartCount"]
            }
            found.append(f"{name(pod)} restarted: {', '.join(sorted(reasons))}")
        if pod["status"]["phase"] == "Failed" and phase != "Failed":
            found.append(f"{name(pod)} failed: {pod['status'].get('reason')}")
    return found


def kubectl(context: str, *args: str) -> Any:
    command = ["kubectl", "--context", context, "get", *args]
    return json.loads(subprocess.run(command, check=True, stdout=subprocess.PIPE).stdout)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--context", required=True, help="the cluster, as kubectl names it")
    parser.add_argument("--seconds", type=int, default=60)
    options = parser.parse_args()

    [node] = kubectl(options.context, "nodes", "--output=json")["items"]
    path = f"/api/v1/nodes/{node['metadata']['name']}/proxy/stats/summary"
    pods = ["pods", "--all-namespaces", "--output=json"]

    before = kubectl(options.context, *pods)
    samples = []
    end = time.monotonic() + options.seconds
    while not samples or time.monotonic() < end:
        samples.append(read_sample(kubectl(options.context, "--raw", path)))
        time.sleep(EVERY)

    print(table(samples))
    found = crashes(before, kubectl(options.context, *pods))
    for crash in found:
        print(crash, file=sys.stderr)
    return 1 if found else 0


if __name__ == "__main__":
    sys.exit(main())
