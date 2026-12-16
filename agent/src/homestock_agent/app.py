"""HTTP application of the AI service."""

from fastapi import FastAPI


def create_app() -> FastAPI:
    app = FastAPI(title="Homestock AI service")

    @app.get("/health")
    async def health() -> dict[str, str]:
        return {"status": "UP"}

    return app
