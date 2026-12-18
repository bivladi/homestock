"""Settings from the environment. Containers set them; see deploy/compose/compose.yaml."""

import os
from collections.abc import Mapping
from dataclasses import dataclass

LOCAL_KEYCLOAK = "http://localhost:8081/realms/homestock"


@dataclass(frozen=True)
class Settings:
    # Tokens name this address as issuer.
    issuer: str
    # Where the agent fetches Keycloak's keys and exchanges tokens.
    keycloak_url: str
    # The agent's own client secret in Keycloak. Not given, the agent cannot call Java.
    client_secret: str
    # Where Java answers.
    core_url: str
    # The test endpoints exist only for "local" and "ci".
    profile: str

    @classmethod
    def from_environment(cls, environment: Mapping[str, str] = os.environ) -> "Settings":
        return cls(
            issuer=environment.get("HOMESTOCK_ISSUER", LOCAL_KEYCLOAK),
            keycloak_url=environment.get("HOMESTOCK_KEYCLOAK_URL", LOCAL_KEYCLOAK),
            client_secret=environment.get("HOMESTOCK_AGENT_CLIENT_SECRET", ""),
            core_url=environment.get("HOMESTOCK_CORE_URL", "http://localhost:8082"),
            profile=environment.get("HOMESTOCK_PROFILE", "production"),
        )

    @property
    def has_test_endpoints(self) -> bool:
        return self.profile in ("local", "ci")
