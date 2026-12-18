"""One address serves the whole app. The path decides which service answers."""

from urllib.error import HTTPError
from urllib.request import urlopen

import pytest
from conftest import PORTS, Stack

pytestmark = pytest.mark.docker


def get(stack: Stack, path: str) -> tuple[int, list[str]]:
    try:
        response = urlopen(stack.app_url + path, timeout=30)
    except HTTPError as error:
        response = error
    with response:
        return response.status, response.read().decode().splitlines()


@pytest.mark.parametrize(
    ("path", "service"),
    [
        ("/api/me", "bff"),
        ("/api/agent/whoami?x=1", "bff"),
        ("/oauth2/authorization/homestock", "bff"),
        ("/login/oauth2/code/homestock", "bff"),
        ("/logout", "bff"),
        ("/", "web"),
        ("/households/1", "web"),
        ("/apiary", "web"),
        ("/logout-help", "web"),
    ],
)
def test_path_goes_to(stack: Stack, path: str, service: str) -> None:
    status, lines = get(stack, path)

    assert status == 200
    assert f"Name: {service}" in lines
    assert f"GET {path} HTTP/1.1" in lines


def test_forwards_the_public_address(stack: Stack) -> None:
    """The BFF builds its login redirects from this."""
    _, lines = get(stack, "/api/me")

    assert f"Host: localhost:{PORTS['HOMESTOCK_PORT']}" in lines
    assert f"X-Forwarded-Port: {PORTS['HOMESTOCK_PORT']}" in lines
    assert "X-Forwarded-Proto: http" in lines


def test_unavailable_service_gives_502(stack: Stack) -> None:
    stack.compose("stop", "fake-bff")
    try:
        assert get(stack, "/api/me")[0] == 502
        assert get(stack, "/")[0] == 200
    finally:
        stack.compose("start", "fake-bff")
