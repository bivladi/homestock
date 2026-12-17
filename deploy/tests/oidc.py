"""Signs in and exchanges tokens the way a browser and our services do."""

import base64
import hashlib
import html
import json
import re
import secrets
from http.cookiejar import CookieJar, DefaultCookiePolicy
from typing import NamedTuple
from urllib.error import HTTPError
from urllib.parse import parse_qs, urlencode, urlsplit
from urllib.request import HTTPCookieProcessor, HTTPRedirectHandler, Request, build_opener

from conftest import Stack

CALLBACK = f"{Stack.app_url}/login/oauth2/code/homestock"
REALM = f"{Stack.keycloak_url}/realms/homestock"
TOKEN_URL = f"{REALM}/protocol/openid-connect/token"
PASSWORD = "homestock-local-only"


class Tokens(NamedTuple):
    access: str
    id: str


class Page(NamedTuple):
    status: int
    location: str
    text: str


class _StopAtCallback(HTTPRedirectHandler):
    """The BFF does not run in these tests, so a redirect to it is the end."""

    def redirect_request(self, req, fp, code, msg, headers, newurl):  # type: ignore[no-untyped-def]
        if newurl.startswith(CALLBACK):
            return None
        return super().redirect_request(req, fp, code, msg, headers, newurl)


class Browser:
    def __init__(self) -> None:
        # Keycloak marks its cookies as secure. Like browsers, accept them on http://localhost.
        policy = DefaultCookiePolicy(secure_protocols=("http", "https"))
        self._opener = build_opener(HTTPCookieProcessor(CookieJar(policy)), _StopAtCallback)

    def open(self, url: str, form: dict[str, str] | None = None) -> Page:
        data = urlencode(form).encode() if form is not None else None
        try:
            response = self._opener.open(Request(url, data=data), timeout=30)
        except HTTPError as error:
            response = error
        with response:
            location = response.headers.get("Location", "")
            return Page(response.status, location, response.read().decode())

    def submit(self, page: Page, form_id: str, values: dict[str, str]) -> Page:
        form = re.search(rf'<form[^>]*id="{form_id}"[^>]*>', page.text)
        assert form, f"no form {form_id} in:\n{page.text}"
        action = re.search(r'action="([^"]+)"', form[0])
        assert action
        return self.open(html.unescape(action[1]), values)


def login_url(challenge: str | None, page: str = "auth") -> str:
    query = {
        "client_id": "homestock-bff",
        "response_type": "code",
        "scope": "openid profile email",
        "redirect_uri": CALLBACK,
        "state": "test",
    }
    if challenge:
        query |= {"code_challenge": challenge, "code_challenge_method": "S256"}
    return f"{REALM}/protocol/openid-connect/{page}?{urlencode(query)}"


def pkce() -> tuple[str, str]:
    verifier = secrets.token_urlsafe(48)
    digest = hashlib.sha256(verifier.encode()).digest()
    return verifier, base64.urlsafe_b64encode(digest).rstrip(b"=").decode()


def callback_parameters(page: Page) -> dict[str, str]:
    assert page.location.startswith(CALLBACK), page
    return {name: values[0] for name, values in parse_qs(urlsplit(page.location).query).items()}


def sign_in(email: str, password: str = PASSWORD) -> Tokens:
    verifier, challenge = pkce()
    browser = Browser()
    page = browser.open(login_url(challenge))
    response = browser.submit(page, "kc-form-login", {"username": email, "password": password})
    status, body = request_token(
        "homestock-bff",
        {
            "grant_type": "authorization_code",
            "code": callback_parameters(response)["code"],
            "redirect_uri": CALLBACK,
            "code_verifier": verifier,
        },
    )
    assert status == 200, body
    return Tokens(access=body["access_token"], id=body["id_token"])


def exchange(client: str, token: str, audience: str) -> tuple[int, dict]:
    """Ask for a token for one service in place of the given one."""
    return request_token(client, exchange_form(token, audience))


def exchange_form(token: str, audience: str) -> dict[str, str]:
    return {
        "grant_type": "urn:ietf:params:oauth:grant-type:token-exchange",
        "subject_token": token,
        "subject_token_type": "urn:ietf:params:oauth:token-type:access_token",
        "audience": audience,
        "scope": f"{audience}-access",
    }


def request_token(client: str, form: dict[str, str]) -> tuple[int, dict]:
    credentials = base64.b64encode(f"{client}:{client}-local-only".encode()).decode()
    request = Request(
        TOKEN_URL,
        data=urlencode(form).encode(),
        headers={"Authorization": f"Basic {credentials}"},
    )
    try:
        with build_opener().open(request, timeout=30) as response:
            return response.status, json.load(response)
    except HTTPError as error:
        with error:
            return error.code, json.load(error)


def claims(token: str) -> dict:
    """The content of a token. It does not check the signature."""
    payload = token.split(".")[1]
    return json.loads(base64.urlsafe_b64decode(payload + "=" * (-len(payload) % 4)))


def audiences(token: str) -> set[str]:
    audience = claims(token).get("aud", [])
    return {audience} if isinstance(audience, str) else set(audience)
