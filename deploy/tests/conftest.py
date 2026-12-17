"""Starts a separate copy of the local stack, so the developer's own stack and data are safe."""

import os
import subprocess
from collections.abc import Iterator
from pathlib import Path

import pytest

TESTS = Path(__file__).resolve().parent
COMPOSE_FILE = TESTS.parent / "compose" / "compose.yaml"
REALM_FILE = TESTS.parent / "compose" / "keycloak" / "homestock-realm.json"
TEST_COMPOSE_FILE = TESTS / "compose.test.yaml"

PORTS = {
    "HOMESTOCK_PORT": "18080",
    "KEYCLOAK_PORT": "18081",
    "MAILPIT_PORT": "18025",
    "SMTP_PORT": "11025",
    "POSTGRES_PORT": "15432",
}


class Stack:
    app_url = f"http://localhost:{PORTS['HOMESTOCK_PORT']}"
    keycloak_url = f"http://localhost:{PORTS['KEYCLOAK_PORT']}"
    mailpit_url = f"http://localhost:{PORTS['MAILPIT_PORT']}"

    def __init__(self, project: str, files: list[Path]) -> None:
        self._command = ["docker", "compose", "--project-name", project]
        for file in files:
            self._command += ["--file", str(file)]

    def compose(self, *args: str, check: bool = True) -> subprocess.CompletedProcess:
        result = subprocess.run(
            [*self._command, *args],
            env={**os.environ, **PORTS},
            stdin=subprocess.DEVNULL,
            capture_output=True,
            encoding="utf-8",
        )
        if check and result.returncode != 0:
            pytest.fail(f"docker compose {' '.join(args)}\n{result.stdout}{result.stderr}")
        return result

    def start(self) -> None:
        result = self.compose("up", "--detach", "--wait", check=False)
        if result.returncode != 0:
            logs = self.compose("logs", "--no-color", "--tail", "50", check=False).stdout
            pytest.fail(f"The stack did not start.\n{result.stderr}\n{logs}")

    def remove(self) -> None:
        self.compose("down", "--volumes", "--remove-orphans")


@pytest.fixture(scope="session")
def stack() -> Iterator[Stack]:
    files = [COMPOSE_FILE, *([TEST_COMPOSE_FILE] if TEST_COMPOSE_FILE.exists() else [])]
    stack = Stack("homestock-test", files)
    stack.remove()
    try:
        stack.start()
        yield stack
    finally:
        stack.remove()
