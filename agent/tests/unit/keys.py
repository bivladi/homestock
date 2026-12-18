"""Tokens signed by keys made for the tests, shaped like Keycloak's tokens for the agent."""

import time
from typing import Any

import jwt
from cryptography.hazmat.primitives.asymmetric import rsa

from homestock_agent.settings import Settings

ISSUER = "http://localhost:8081/realms/homestock"
KEY = rsa.generate_private_key(public_exponent=65537, key_size=2048)
OTHER_KEY = rsa.generate_private_key(public_exponent=65537, key_size=2048)

SETTINGS = Settings(
    issuer=ISSUER,
    keycloak_url="http://keycloak.test/realms/homestock",
    client_secret="test-secret",
    core_url="http://core.test",
    profile="ci",
)


def token(signed_by: rsa.RSAPrivateKey = KEY, /, **changes: object) -> str:
    """A token from the BFF for the agent. A change to None leaves the claim out."""
    now = int(time.time())
    claims: dict[str, Any] = {
        "iss": ISSUER,
        "sub": "user-1",
        "aud": "homestock-agent",
        "azp": "homestock-bff",
        "iat": now - 60,
        "exp": now + 240,
        "name": "Anna Adams",
    }
    claims.update(changes)
    present = {name: value for name, value in claims.items() if value is not None}
    return jwt.encode(present, signed_by, algorithm="RS256")


def signing_key(_token: str) -> Any:
    """Stands in for Keycloak's key endpoint, which knows only KEY."""
    return KEY.public_key()
