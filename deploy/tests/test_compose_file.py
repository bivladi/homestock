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
