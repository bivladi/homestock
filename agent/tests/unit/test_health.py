from fastapi.testclient import TestClient

from homestock_agent.app import create_app


def test_health_reports_up() -> None:
    response = TestClient(create_app()).get("/health")

    assert response.status_code == 200
    assert response.json() == {"status": "UP"}
