"""The test helpers themselves, without Docker."""

from client import event_numbers, form_action


def test_finds_the_address_a_form_sends_to() -> None:
    page = '<form id="kc-form-login" class="x" action="http://kc/login?a=1&amp;b=2" method="post">'

    assert form_action(page, "kc-form-login") == "http://kc/login?a=1&b=2"


def test_reads_event_numbers() -> None:
    lines = [b"id: 0\n", b"event: tick\n", b"data: 0\n", b"\n", b"data: 1\n"]

    assert event_numbers(lines) == [0, 1]
