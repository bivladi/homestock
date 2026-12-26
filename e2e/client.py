"""Signs in and calls the application the way a browser does. Standard library only."""

import base64
import hashlib
import html
import json
import re
import secrets
import time
from dataclasses import dataclass
from http.client import HTTPConnection
from http.cookiejar import CookieJar, DefaultCookiePolicy
from urllib.error import HTTPError
from urllib.parse import parse_qs, urlencode, urlsplit
from urllib.request import HTTPCookieProcessor, HTTPRedirectHandler, Request, build_opener

from conftest import APP, PASSWORD, REALM

CALLBACK = f"{APP}/login/oauth2/code/homestock"
TOKEN_URL = f"{REALM}/protocol/openid-connect/token"


@dataclass
class Page:
    status: int
    url: str
    headers: dict[str, str]
    text: str

    def json(self) -> dict:  # type: ignore[type-arg]
        return json.loads(self.text)  # type: ignore[no-any-return]


def form_action(page_text: str, form_id: str) -> str:
    form = re.search(rf'<form[^>]*id="{form_id}"[^>]*>', page_text)
    assert form, f"no form {form_id} in:\n{page_text[:2000]}"
    action = re.search(r'action="([^"]+)"', form[0])
    assert action
    return html.unescape(action[1])


class Browser:
    """Keeps cookies, follows redirects, and never sees a token."""

    def __init__(self, stop_at: str | None = None) -> None:
        # Keycloak marks its cookies as secure. Like browsers, accept them on http://localhost.
        self.cookies = CookieJar(DefaultCookiePolicy(secure_protocols=("http", "https")))
        stop = stop_at

        class Redirects(HTTPRedirectHandler):
            def redirect_request(self, req, fp, code, msg, headers, newurl):  # type: ignore[no-untyped-def]
                if stop and newurl.startswith(stop):
                    return None
                return super().redirect_request(req, fp, code, msg, headers, newurl)

        self._opener = build_opener(HTTPCookieProcessor(self.cookies), Redirects)

    def open(
        self,
        url: str,
        form: dict[str, str] | None = None,
        method: str | None = None,
        headers: dict[str, str] | None = None,
    ) -> Page:
        if url.startswith("/"):
            url = APP + url
        data = urlencode(form).encode() if form is not None else None
        request = Request(url, data=data, method=method, headers=headers or {})
        try:
            response = self._opener.open(request, timeout=30)
        except HTTPError as error:
            response = error
        with response:
            return Page(
                response.status, response.url, dict(response.headers), response.read().decode()
            )

    def send_json(self, method: str, path: str, body: object, csrf: bool = True) -> Page:
        """A change with a JSON body, with the CSRF header as the web app sends it."""
        headers = {"Content-Type": "application/json"}
        if csrf:
            if self.cookie("XSRF-TOKEN") is None:
                self.open("/api/me")  # The BFF sets its CSRF cookie with any answer.
            token = self.cookie("XSRF-TOKEN")
            assert token, "the BFF has not set its CSRF cookie"
            headers["X-XSRF-TOKEN"] = token
        if path.startswith("/"):
            path = APP + path
        request = Request(path, data=json.dumps(body).encode(), method=method, headers=headers)
        try:
            response = self._opener.open(request, timeout=30)
        except HTTPError as error:
            response = error
        with response:
            return Page(
                response.status, response.url, dict(response.headers), response.read().decode()
            )

    def cookie(self, name: str) -> str | None:
        return next((c.value for c in self.cookies if c.name == name), None)

    def cookie_header(self) -> str:
        """The cookies the browser sends to the application."""
        return "; ".join(f"{c.name}={c.value}" for c in self.cookies)

    def sign_in(self, email: str, return_to: str = "/") -> Page:
        page = self.open(f"/oauth2/authorization/homestock?{urlencode({'returnTo': return_to})}")
        action = form_action(page.text, "kc-form-login")
        return self.open(action, {"username": email, "password": PASSWORD})

    def sign_out(self) -> Page:
        token = self.cookie("XSRF-TOKEN")
        assert token, "the BFF has not set its CSRF cookie"
        return self.open("/logout", method="POST", headers={"X-XSRF-TOKEN": token})


# Tokens straight from Keycloak, as the BFF and the agent get them, to send to services directly.


def login_token(email: str) -> str:
    """The token the BFF gets at sign-in, which no service should accept."""
    verifier = secrets.token_urlsafe(48)
    challenge = base64.urlsafe_b64encode(hashlib.sha256(verifier.encode()).digest()).rstrip(b"=")
    query = {
        "client_id": "homestock-bff",
        "response_type": "code",
        "scope": "openid profile email",
        "redirect_uri": CALLBACK,
        "state": "e2e",
        "code_challenge": challenge.decode(),
        "code_challenge_method": "S256",
    }
    browser = Browser(stop_at=CALLBACK)
    page = browser.open(f"{REALM}/protocol/openid-connect/auth?{urlencode(query)}")
    answer = browser.open(
        form_action(page.text, "kc-form-login"), {"username": email, "password": PASSWORD}
    )
    location = answer.headers.get("Location", "")
    assert location.startswith(CALLBACK), answer
    code = parse_qs(urlsplit(location).query)["code"][0]
    status, body = request_token(
        "homestock-bff",
        "homestock-bff-local-only",
        {
            "grant_type": "authorization_code",
            "code": code,
            "redirect_uri": CALLBACK,
            "code_verifier": verifier,
        },
    )
    assert status == 200, body
    token: str = body["access_token"]
    return token


def exchange(client: str, token: str, audience: str) -> str:
    status, body = request_token(
        client,
        f"{client}-local-only",
        {
            "grant_type": "urn:ietf:params:oauth:grant-type:token-exchange",
            "subject_token": token,
            "subject_token_type": "urn:ietf:params:oauth:token-type:access_token",
            "audience": audience,
            "scope": f"{audience}-access",
        },
    )
    assert status == 200, body
    exchanged: str = body["access_token"]
    return exchanged


def request_token(client: str, secret: str, form: dict[str, str]) -> tuple[int, dict]:  # type: ignore[type-arg]
    credentials = base64.b64encode(f"{client}:{secret}".encode()).decode()
    request = Request(TOKEN_URL, urlencode(form).encode())
    request.add_header("Authorization", f"Basic {credentials}")
    try:
        with build_opener().open(request, timeout=30) as response:
            return response.status, json.load(response)
    except HTTPError as error:
        with error:
            return error.code, json.load(error)


def claims(token: str) -> dict:  # type: ignore[type-arg]
    payload = token.split(".")[1]
    return json.loads(base64.urlsafe_b64decode(payload + "=" * (-len(payload) % 4)))  # type: ignore[no-any-return]


def call(url: str, token: str) -> Page:
    """A call straight to Java or Python, past Traefik and the BFF."""
    request = Request(url, headers={"Authorization": f"Bearer {token}"})
    try:
        response = build_opener().open(request, timeout=30)
    except HTTPError as error:
        response = error
    with response:
        return Page(response.status, url, dict(response.headers), response.read().decode())


# Streaming


def event_numbers(lines: list[bytes]) -> list[int]:
    return [int(line.split(b":", 1)[1]) for line in lines if line.startswith(b"data:")]


def stream_arrivals(browser: Browser, path: str, stop_after: float | None = None) -> list[float]:
    """Seconds after the request at which each event arrived. Hangs up after stop_after."""
    parts = urlsplit(APP)
    connection = HTTPConnection(parts.hostname, parts.port, timeout=200)
    start = time.monotonic()
    arrivals: list[float] = []
    try:
        connection.request("GET", path, headers={"Cookie": browser.cookie_header()})
        response = connection.getresponse()
        assert response.status == 200, f"{response.status} {response.read()!r}"
        assert response.getheader("Content-Type", "").startswith("text/event-stream")
        while stop_after is None or time.monotonic() - start < stop_after:
            # Not response.fp: that misses the last chunk and waits for the connection to close.
            line = response.readline()
            if not line:
                break
            if line.startswith(b"data:"):
                arrivals.append(time.monotonic() - start)
    finally:
        connection.close()
    return arrivals
