"""Which tokens the agent accepts: see section 3.3 of docs/specs/001-foundation.md."""

from collections.abc import Callable
from dataclasses import dataclass
from typing import Annotated, Any

import jwt
from fastapi import Depends, HTTPException, Request
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer

AUDIENCE = "homestock-agent"
CALLING_CLIENTS = frozenset({"homestock-bff"})
CLOCK_TOLERANCE_SECONDS = 10

SigningKey = Callable[[str], Any]


def keycloak_signing_key(keycloak_url: str) -> SigningKey:
    """Fetches Keycloak's keys once and again only for a key it has not seen."""
    keys = jwt.PyJWKClient(f"{keycloak_url}/protocol/openid-connect/certs", cache_keys=True)
    return lambda token: keys.get_signing_key_from_jwt(token).key


@dataclass(frozen=True)
class Caller:
    token: str
    claims: dict[str, Any]


class InvalidTokenError(Exception):
    pass


class TokenChecker:
    def __init__(self, issuer: str, signing_key: SigningKey) -> None:
        self._issuer = issuer
        self._signing_key = signing_key

    def check(self, token: str) -> Caller:
        try:
            claims: dict[str, Any] = jwt.decode(
                token,
                self._signing_key(token),
                algorithms=["RS256"],
                audience=AUDIENCE,
                issuer=self._issuer,
                leeway=CLOCK_TOLERANCE_SECONDS,
                options={"require": ["exp", "iss", "aud", "sub", "azp"]},
            )
        except jwt.PyJWTError as error:
            raise InvalidTokenError(type(error).__name__) from error
        if claims["azp"] not in CALLING_CLIENTS:
            raise InvalidTokenError("calling client not allowed")
        return Caller(token=token, claims=claims)


_bearer = HTTPBearer(auto_error=False)


# A plain function, so FastAPI runs it in a thread: fetching keys must not block other requests.
def require_caller(
    request: Request,
    credentials: Annotated[HTTPAuthorizationCredentials | None, Depends(_bearer)],
) -> Caller:
    unauthorized = HTTPException(401, "A valid token is needed", {"WWW-Authenticate": "Bearer"})
    if credentials is None:
        raise unauthorized
    checker: TokenChecker = request.app.state.token_checker
    try:
        return checker.check(credentials.credentials)
    except InvalidTokenError as error:
        raise unauthorized from error
