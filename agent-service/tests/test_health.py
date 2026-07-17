from fastapi.testclient import TestClient

from app.main import app


def test_health_endpoint() -> None:
    with TestClient(app) as client:
        response = client.get("/api/v1/health")

    assert response.status_code == 200
    payload = response.json()
    assert payload["service"] == "finagent-agent-service"
    assert payload["status"] == "UP"
    assert payload["version"] == "0.1.0"
    assert payload["timestamp"]

