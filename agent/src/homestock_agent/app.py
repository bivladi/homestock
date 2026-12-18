"""HTTP application of the AI service."""

import logging
from collections.abc import AsyncIterator
from contextlib import asynccontextmanager

import httpx2
from fastapi import FastAPI

from homestock_agent import dev_endpoints
from homestock_agent.core_client import CoreClient
from homestock_agent.settings import Settings
from homestock_agent.tokens import SigningKey, TokenChecker, keycloak_signing_key


def create_app(
    settings: Settings | None = None,
    signing_key: SigningKey | None = None,
    transport: httpx2.AsyncBaseTransport | None = None,
) -> FastAPI:
    """Tests pass their own keys and a stand-in for Keycloak and Java."""
    settings = settings or Settings.from_environment()
    logging.basicConfig(level=logging.INFO, format="%(levelname)s %(name)s: %(message)s")

    @asynccontextmanager
    async def lifespan(app: FastAPI) -> AsyncIterator[None]:
        async with httpx2.AsyncClient(transport=transport, timeout=10) as http:
            app.state.core_client = CoreClient(settings, http)
            yield

    app = FastAPI(title="Homestock AI service", lifespan=lifespan)
    app.state.token_checker = TokenChecker(
        settings.issuer, signing_key or keycloak_signing_key(settings.keycloak_url)
    )

    @app.get("/health")
    async def health() -> dict[str, str]:
        return {"status": "UP"}

    if settings.has_test_endpoints:
        app.include_router(dev_endpoints.router)

    return app
