import pytest
from measure_memory import Sample, crashes, read_sample, table

MIB = 1024 * 1024


def summary(node: int, **pods: int) -> dict:
    return {
        "node": {"memory": {"workingSetBytes": node * MIB}},
        "pods": [
            {
                "podRef": {"namespace": "homestock", "name": f"{name}-6f94687f67-d7t5d"},
                "containers": [
                    {"memory": {"workingSetBytes": size * MIB}},
                    # A container that has just started has no number yet.
                    {"memory": {}},
                ],
            }
            for name, size in pods.items()
        ],
    }


def pod(name: str, restarts: int = 0, last: str = "", phase: str = "Running") -> dict:
    state = {"terminated": {"reason": last}} if last else {}
    return {
        "metadata": {"namespace": "homestock", "name": name},
        "status": {
            "phase": phase,
            "reason": "Evicted" if phase == "Failed" else None,
            "containerStatuses": [{"restartCount": restarts, "lastState": state}],
        },
    }


def test_a_sample_adds_up_the_containers_of_a_pod() -> None:
    assert read_sample(summary(900, bff=200)) == Sample(
        node=900 * MIB, pods={"homestock/bff-6f94687f67-d7t5d": 200 * MIB}
    )


def test_the_table_shows_usual_and_highest_use() -> None:
    samples = [
        read_sample(summary(900, bff=200, web=5)),
        read_sample(summary(1200, bff=500, web=5)),
        read_sample(summary(910, bff=210, web=5)),
    ]

    assert table(samples).splitlines() == [
        "| Pod | Usual, MiB | Highest, MiB |",
        "|---|---|---|",
        "| homestock/bff-6f94687f67-d7t5d | 210 | 500 |",
        "| homestock/web-6f94687f67-d7t5d | 5 | 5 |",
        "| **Whole server** | **910** | **1200** |",
    ]


def test_restarts_and_kills_are_reported() -> None:
    before = {"items": [pod("bff"), pod("web", restarts=2), pod("agent")]}
    after = {
        "items": [
            pod("bff", restarts=1, last="OOMKilled"),
            pod("web", restarts=2),
            pod("agent", phase="Failed"),
        ]
    }

    assert crashes(before, after) == [
        "homestock/bff restarted: OOMKilled",
        "homestock/agent failed: Evicted",
    ]
    assert crashes(before, before) == []


def test_nothing_measured_is_an_error() -> None:
    with pytest.raises(ValueError, match="no sample"):
        table([])
