"""Answers stream from Python through the BFF without delay (spec 3.7, ADR 2)."""

import time

import pytest
from client import Browser, stream_arrivals
from conftest import Stack

pytestmark = [pytest.mark.docker, pytest.mark.usefixtures("stack")]


@pytest.fixture(scope="module")
def browser() -> Browser:
    browser = Browser()
    assert browser.sign_in("anna@example.com").status == 200
    return browser


def test_events_arrive_one_by_one(browser: Browser) -> None:
    arrivals = stream_arrivals(browser, "/api/agent/stream-check")

    assert len(arrivals) == 20
    assert arrivals[0] < 1
    gaps = [later - earlier for earlier, later in zip(arrivals, arrivals[1:], strict=False)]
    assert max(gaps) < 1
    # 19 gaps of half a second: anything much shorter means they came in one batch.
    assert arrivals[-1] - arrivals[0] >= 9


def test_long_stream_is_not_cut_off(browser: Browser) -> None:
    arrivals = stream_arrivals(browser, "/api/agent/stream-check?count=240&interval=0.5")

    assert len(arrivals) == 240


def test_leaving_ends_the_stream_in_python(browser: Browser, stack: Stack) -> None:
    started = time.time()

    arrivals = stream_arrivals(browser, "/api/agent/stream-check?count=60", stop_after=3)
    left = time.time()

    assert 4 <= len(arrivals) < 60
    while time.time() - left < 5:
        if "stream-check cancelled" in stack.logs("agent", since=started - 1):
            break
        time.sleep(0.25)
    else:
        pytest.fail("Python kept streaming more than 5 seconds after the client left")
