"""The test helpers themselves, without Docker."""

import socket
import threading
import time

import client
import pytest
from client import event_numbers, form_action


def test_finds_the_address_a_form_sends_to() -> None:
    page = '<form id="kc-form-login" class="x" action="http://kc/login?a=1&amp;b=2" method="post">'

    assert form_action(page, "kc-form-login") == "http://kc/login?a=1&b=2"


def test_reads_event_numbers() -> None:
    lines = [b"id: 0\n", b"event: tick\n", b"data: 0\n", b"\n", b"data: 1\n"]

    assert event_numbers(lines) == [0, 1]


def test_a_stream_is_over_at_its_last_chunk(monkeypatch: pytest.MonkeyPatch) -> None:
    # Traefik keeps the connection open for the next request for 180 seconds; this server for 2.
    def answer(server: socket.socket) -> None:
        connection, _ = server.accept()
        with connection:
            connection.recv(65536)
            connection.sendall(
                b"HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\n"
                b"Transfer-Encoding: chunked\r\n\r\n"
                b"9\r\ndata: 0\n\n\r\n9\r\ndata: 1\n\n\r\n0\r\n\r\n"
            )
            time.sleep(2)

    with socket.create_server(("127.0.0.1", 0)) as server:
        monkeypatch.setattr(client, "APP", f"http://127.0.0.1:{server.getsockname()[1]}")
        threading.Thread(target=answer, args=(server,), daemon=True).start()
        started = time.monotonic()

        arrivals = client.stream_arrivals(client.Browser(), "/")

        assert len(arrivals) == 2
        assert time.monotonic() - started < 1
