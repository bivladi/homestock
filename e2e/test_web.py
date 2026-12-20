"""The web app as Traefik and nginx serve it."""

from urllib.request import urlopen

import pytest
from conftest import APP

pytestmark = [pytest.mark.docker, pytest.mark.usefixtures("stack")]


def test_the_page_is_checked_again_on_every_visit() -> None:
    # Otherwise a browser keeps an old index.html after an update, which names files that the new
    # build no longer has.
    for path in ("/", "/households/any", "/index.html"):
        with urlopen(APP + path, timeout=30) as response:
            assert response.headers.get("Cache-Control") == "no-cache", path


def test_built_files_are_kept() -> None:
    with urlopen(APP + "/", timeout=30) as response:
        page = response.read().decode()
    script = page.split('src="', 1)[1].split('"', 1)[0]
    with urlopen(APP + script, timeout=30) as response:
        assert "immutable" in (response.headers.get("Cache-Control") or "")
