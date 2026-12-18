import asyncio
import dataclasses
import logging

import pytest
from fastapi.testclient import TestClient

from homestock_agent.app import create_app
from homestock_agent.dev_endpoints import ticks
from tests.unit.keys import SETTINGS, signing_key, token

AUTH = {"Authorization": f"Bearer {token()}"}


def client(profile: str = "ci") -> TestClient:
    settings = dataclasses.replace(SETTINGS, profile=profile)
    return TestClient(create_app(settings, signing_key=signing_key))


def test_sends_numbered_events_in_order() -> None:
    response = client().get("/api/agent/stream-check?count=3&interval=0.1", headers=AUTH)

    assert response.status_code == 200
    assert response.headers["Content-Type"].startswith("text/event-stream")
    assert response.headers["Cache-Control"] == "no-cache"
    assert response.text == "".join(f"id: {n}\nevent: tick\ndata: {n}\n\n" for n in range(3))


@pytest.mark.parametrize("query", ["count=0", "count=601", "interval=0.05", "interval=5"])
def test_refuses_settings_out_of_range(query: str) -> None:
    assert client().get(f"/api/agent/stream-check?{query}", headers=AUTH).status_code == 422


@pytest.mark.parametrize("path", ["/api/agent/stream-check", "/api/agent/whoami"])
def test_test_endpoints_exist_only_for_local_and_ci(path: str) -> None:
    assert client("local").get(path).status_code == 401
    assert client("production").get(path, headers=AUTH).status_code == 404


def test_logs_when_the_client_leaves_early(caplog: pytest.LogCaptureFixture) -> None:
    async def read_one_and_leave() -> None:
        events = ticks(count=5, interval=0.1)
        await anext(events)
        await events.aclose()

    with caplog.at_level(logging.INFO):
        asyncio.run(read_one_and_leave())

    assert "stream-check cancelled after 1 events" in caplog.messages
