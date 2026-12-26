"""Starts a separate copy of the whole application, so the developer's own stack is safe."""

import json
import os
import subprocess
import time
from collections.abc import Iterator
from pathlib import Path
from typing import Any
from urllib.parse import urlencode
from urllib.request import Request, urlopen

import pytest

E2E = Path(__file__).resolve().parent
ROOT = E2E.parent
FILES = [ROOT / "deploy/compose/compose.yaml", E2E / "compose.e2e.yaml"]

SETTINGS = {
    "HOMESTOCK_PORT": "28080",
    "KEYCLOAK_PORT": "28081",
    "MAILPIT_PORT": "28025",
    "SMTP_PORT": "21025",
    "POSTGRES_PORT": "25432",
    "BACKEND_PORT": "28082",
    "AGENT_PORT": "28084",
    # Traefik sends requests to the containers, not to services run from an IDE.
    "BFF_URL": "http://bff:8083",
    "WEB_URL": "http://web:8080",
    "HOMESTOCK_PROFILE": "ci",
}

APP = f"http://localhost:{SETTINGS['HOMESTOCK_PORT']}"
KEYCLOAK = f"http://localhost:{SETTINGS['KEYCLOAK_PORT']}"
REALM = f"{KEYCLOAK}/realms/homestock"
JAVA = f"http://localhost:{SETTINGS['BACKEND_PORT']}"
PYTHON = f"http://localhost:{SETTINGS['AGENT_PORT']}"
# The demo users' password, and the admin's, in deploy/compose. Local only.
PASSWORD = "homestock-local-only"


class Stack:
    def __init__(self) -> None:
        self._command = ["docker", "compose", "--project-name", "homestock-e2e"]
        for file in FILES:
            self._command += ["--file", str(file)]
        self._command += ["--profile", "app"]

    def compose(self, *args: str, check: bool = True) -> subprocess.CompletedProcess[str]:
        result = subprocess.run(
            [*self._command, *args],
            env={**os.environ, **SETTINGS},
            stdin=subprocess.DEVNULL,
            capture_output=True,
            encoding="utf-8",
        )
        if check and result.returncode != 0:
            pytest.fail(f"docker compose {' '.join(args)}\n{result.stdout}{result.stderr}")
        return result

    def start(self) -> None:
        result = self.compose("up", "--detach", "--wait", "--build", check=False)
        if result.returncode != 0:
            logs = self.compose("logs", "--no-color", "--tail", "50", check=False).stdout
            pytest.fail(f"The application did not start.\n{result.stderr}\n{logs}")

    def restart(self, service: str) -> None:
        self.compose("restart", service)
        self.compose("up", "--detach", "--wait", service)

    def logs(self, service: str, since: float) -> str:
        return self.compose("logs", "--no-color", "--since", str(int(since)), service).stdout

    def remove(self) -> None:
        self.compose("down", "--volumes", "--remove-orphans")


@pytest.fixture(scope="session")
def stack() -> Iterator[Stack]:
    stack = Stack()
    stack.remove()
    try:
        stack.start()
        yield stack
    finally:
        stack.remove()


class Keycloak:
    """Keycloak's admin API, for what a test must change in the realm."""

    def _token(self) -> str:
        form = {
            "grant_type": "password",
            "client_id": "admin-cli",
            "username": "admin",
            "password": PASSWORD,
        }
        url = f"{KEYCLOAK}/realms/master/protocol/openid-connect/token"
        with urlopen(url, urlencode(form).encode(), timeout=30) as response:
            token: str = json.load(response)["access_token"]
            return token

    def call(self, method: str, path: str, body: object | None = None) -> object:
        data = json.dumps(body).encode() if body is not None else None
        request = Request(f"{KEYCLOAK}/admin/realms/homestock{path}", data=data, method=method)
        request.add_header("Authorization", f"Bearer {self._token()}")
        request.add_header("Content-Type", "application/json")
        with urlopen(request, timeout=30) as response:
            text = response.read()
            return json.loads(text) if text else None

    def set_token_lifetime(self, seconds: int) -> None:
        self.call("PUT", "", {"accessTokenLifespan": seconds})

    def user_id(self, email: str) -> str:
        users = self.call("GET", f"/users?email={email}&exact=true")
        assert isinstance(users, list) and users
        user_id: str = users[0]["id"]
        return user_id


@pytest.fixture(scope="session")
def keycloak(stack: Stack) -> Keycloak:
    return Keycloak()


@pytest.fixture
def short_tokens(keycloak: Keycloak) -> Iterator[int]:
    """Tokens that expire after 10 seconds instead of 5 minutes, for this test only."""
    keycloak.set_token_lifetime(10)
    try:
        yield 10
    finally:
        keycloak.set_token_lifetime(300)


class Mailbox:
    """The emails that Mailpit, the stack's mail server, has received."""

    URL = f"http://localhost:{SETTINGS['MAILPIT_PORT']}/api/v1"

    def _get(self, path: str) -> dict[str, Any]:
        with urlopen(f"{self.URL}{path}", timeout=30) as response:
            answer: dict[str, Any] = json.load(response)
            return answer

    def empty(self) -> None:
        with urlopen(Request(f"{self.URL}/messages", method="DELETE"), timeout=30):
            pass

    def wait_for(self, address: str, seconds: float = 30) -> str:
        """The text of the one email to this address."""
        deadline = time.monotonic() + seconds
        while time.monotonic() < deadline:
            messages = [
                message
                for message in self._get("/messages")["messages"]
                if address in [to["Address"] for to in message["To"]]
            ]
            if messages:
                assert len(messages) == 1
                text: str = self._get(f"/message/{messages[0]['ID']}")["Text"]
                return text
            time.sleep(0.2)
        pytest.fail(f"No email to {address} within {seconds} seconds")


@pytest.fixture
def mailbox(stack: Stack) -> Mailbox:
    mailbox = Mailbox()
    mailbox.empty()
    return mailbox


def wait_until_expired(lifetime: int) -> None:
    # The services allow 10 seconds of clock difference, so wait past both.
    time.sleep(lifetime + 11)
