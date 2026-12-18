"""Calls Java on the user's behalf, with a token exchanged for one meant for Java."""

from typing import Any

import httpx2

from homestock_agent.settings import Settings


class CoreUnavailableError(Exception):
    """Keycloak or Java did not give what was asked. The message never holds a token."""


class CoreClient:
    def __init__(self, settings: Settings, http: httpx2.AsyncClient) -> None:
        self._settings = settings
        self._http = http

    async def me(self, user_token: str) -> Any:
        token = await self._exchange(user_token)
        response = await self._call("GET", f"{self._settings.core_url}/api/me", token)
        return response.json()

    async def _exchange(self, user_token: str) -> str:
        try:
            response = await self._http.post(
                f"{self._settings.keycloak_url}/protocol/openid-connect/token",
                auth=("homestock-agent", self._settings.client_secret),
                data={
                    "grant_type": "urn:ietf:params:oauth:grant-type:token-exchange",
                    "subject_token": user_token,
                    "subject_token_type": "urn:ietf:params:oauth:token-type:access_token",
                    "audience": "homestock-core",
                    "scope": "homestock-core-access",
                },
            )
        except httpx2.HTTPError as error:
            raise CoreUnavailableError("Keycloak cannot be reached") from error
        if response.status_code != 200:
            raise CoreUnavailableError(f"Keycloak refused the exchange: {response.status_code}")
        token: str = response.json()["access_token"]
        return token

    async def _call(self, method: str, url: str, token: str) -> httpx2.Response:
        try:
            response = await self._http.request(
                method, url, headers={"Authorization": f"Bearer {token}"}
            )
        except httpx2.HTTPError as error:
            raise CoreUnavailableError("Java cannot be reached") from error
        if response.status_code != 200:
            raise CoreUnavailableError(f"Java answered {response.status_code}")
        return response
