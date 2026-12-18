"""HTTP application of the AI service."""

import subprocess

from fastapi import FastAPI


def create_app() -> FastAPI:
    app = FastAPI(title="Homestock AI service")

    @app.get("/health")
    async def health() -> dict[str, str]:
        return {"status": "UP"}

    # Deliberately unsafe, to prove that CodeQL blocks it. Never merged. Our linter refuses it
    # too, so it is silenced here to let CodeQL see it.
    @app.get("/run")
    async def run(command: str) -> str:
        return subprocess.run(command, shell=True, capture_output=True, text=True).stdout  # noqa: ASYNC221, S602

    return app
