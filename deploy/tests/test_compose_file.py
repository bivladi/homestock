"""Checks that need no running Docker."""

import re

import yaml
from conftest import COMPOSE_FILE, TEST_COMPOSE_FILE

PINNED = re.compile(r"[\w./-]+:[\w.-]+@sha256:[0-9a-f]{64}")


def services() -> dict[str, dict]:
    files = [file for file in (COMPOSE_FILE, TEST_COMPOSE_FILE) if file.exists()]
    return {
        f"{file.name}: {name}": service
        for file in files
        for name, service in yaml.safe_load(file.read_text(encoding="utf-8"))["services"].items()
    }


def test_images_are_pinned() -> None:
    images = {name: service["image"] for name, service in services().items() if "image" in service}
    assert images

    assert {name: image for name, image in images.items() if not PINNED.fullmatch(image)} == {}


def test_ports_are_only_open_on_this_computer() -> None:
    ports = [str(port) for service in services().values() for port in service.get("ports", [])]
    assert ports

    assert [port for port in ports if not port.startswith("127.0.0.1:")] == []


APPLICATION = ["backend", "bff", "agent", "web"]
ROOT = COMPOSE_FILE.parents[2]


def application() -> dict[str, dict]:
    stack = yaml.safe_load(COMPOSE_FILE.read_text(encoding="utf-8"))["services"]
    return {name: stack[name] for name in APPLICATION if name in stack}


def test_application_starts_only_with_just_up() -> None:
    assert set(application()) == set(APPLICATION)

    assert {name: service.get("profiles") for name, service in application().items()} == {
        name: ["app"] for name in APPLICATION
    }


def test_application_reports_when_it_is_ready() -> None:
    assert [name for name, service in application().items() if "healthcheck" not in service] == []


def test_only_traefik_is_reachable_from_outside() -> None:
    assert {name: service.get("ports") for name, service in application().items()} == {
        name: None for name in APPLICATION
    }


def test_each_service_gets_only_its_own_client_secret() -> None:
    def secrets(service: dict) -> set[str]:
        return {name for name in service.get("environment", {}) if name.endswith("CLIENT_SECRET")}

    assert {name: secrets(service) for name, service in application().items()} == {
        "backend": set(),
        "bff": {"HOMESTOCK_BFF_CLIENT_SECRET"},
        "agent": {"HOMESTOCK_AGENT_CLIENT_SECRET"},
        "web": set(),
    }


def dockerfiles() -> dict[str, str]:
    return {name: (ROOT / name / "Dockerfile").read_text(encoding="utf-8") for name in APPLICATION}


def test_base_images_are_pinned() -> None:
    def images(text: str) -> list[str]:
        found = []
        for words in (line.split() for line in text.splitlines()):
            if words[:1] == ["FROM"]:
                found.append(words[1])
            if words[:2] and words[0] == "COPY" and words[1].startswith("--from="):
                found.append(words[1].removeprefix("--from="))
        return found

    pinned = {name: images(text) for name, text in dockerfiles().items()}
    assert all(pinned.values())

    unpinned = {
        name: [image for image in found if not PINNED.fullmatch(image)]
        for name, found in pinned.items()
    }
    assert unpinned == {name: [] for name in APPLICATION}


def test_images_do_not_run_as_root() -> None:
    def user(text: str) -> str | None:
        users = [line.split()[1] for line in text.splitlines() if line.startswith("USER ")]
        return users[-1] if users else None

    users = {name: user(text) for name, text in dockerfiles().items()}

    assert {name: found for name, found in users.items() if found in (None, "root", "0")} == {}
