from __future__ import annotations

from collections.abc import Callable

from fastapi.testclient import TestClient

from app.main import app
from app.tools.expense_schema import KNOWN_EXPENSE_TYPES

HEADERS = [
    "expense_id",
    "employee_id",
    "department",
    "expense_date",
    "submission_date",
    "expense_type",
    "amount",
    "invoice_number",
]
NORMAL_ROW = [
    "BX001",
    "E001",
    "Finance",
    "2026-07-01",
    "2026-07-02",
    next(iter(KNOWN_EXPENSE_TYPES)),
    86.5,
    "FP001",
]


def test_agent_run_api_exposes_run_and_tool_trace(
    workbook_bytes: Callable[[list[str], list[list[object]], str], bytes],
) -> None:
    content = workbook_bytes(HEADERS, [NORMAL_ROW])

    with TestClient(app) as client:
        created = client.post(
            "/api/v1/agent/runs",
            files={"file": ("normal.xlsx", content, "application/octet-stream")},
        )
        assert created.status_code == 201
        run_id = created.json()["run_id"]

        loaded = client.get(f"/api/v1/agent/runs/{run_id}")
        trace = client.get(f"/api/v1/agent/runs/{run_id}/tool-calls")
        report = client.get(f"/api/v1/agent/runs/{run_id}/report")

    assert loaded.status_code == 200
    assert loaded.json()["status"] == "COMPLETED"
    assert trace.status_code == 200
    assert len(trace.json()["items"]) == 6
    assert report.status_code == 200
    assert report.json()["risk_level"] == "LOW"


def test_agent_resume_api_rejects_invalid_human_action(
    workbook_bytes: Callable[[list[str], list[list[object]], str], bytes],
) -> None:
    content = workbook_bytes(HEADERS[:-1], [NORMAL_ROW[:-1]])

    with TestClient(app) as client:
        created = client.post(
            "/api/v1/agent/runs",
            files={"file": ("missing.xlsx", content, "application/octet-stream")},
        )
        run_id = created.json()["run_id"]
        response = client.post(
            f"/api/v1/agent/runs/{run_id}/resume",
            data={"action": "APPROVE", "reviewer": "reviewer-001"},
        )

    assert response.status_code == 422
    assert "REPLACE_FILE" in response.json()["detail"]


def test_agent_resume_api_accepts_replacement_file(
    workbook_bytes: Callable[[list[str], list[list[object]], str], bytes],
) -> None:
    missing = workbook_bytes(HEADERS[:-1], [NORMAL_ROW[:-1]])
    corrected = workbook_bytes(HEADERS, [NORMAL_ROW])

    with TestClient(app) as client:
        created = client.post(
            "/api/v1/agent/runs",
            files={"file": ("missing.xlsx", missing, "application/octet-stream")},
        )
        run_id = created.json()["run_id"]
        response = client.post(
            f"/api/v1/agent/runs/{run_id}/resume",
            data={"action": "REPLACE_FILE", "reviewer": "reviewer-001"},
            files={
                "replacement_file": (
                    "corrected.xlsx",
                    corrected,
                    "application/octet-stream",
                )
            },
        )

    assert response.status_code == 200
    assert response.json()["status"] == "COMPLETED"
    assert response.json()["attempts"]["parse_excel"] == 2


def test_agent_review_context_exposes_original_row_and_finding_location(
    workbook_bytes: Callable[[list[str], list[list[object]], str], bytes],
) -> None:
    high_risk_row = [*NORMAL_ROW]
    high_risk_row[6] = 15001

    with TestClient(app) as client:
        created = client.post(
            "/api/v1/agent/runs",
            files={
                "file": (
                    "high-risk.xlsx",
                    workbook_bytes(HEADERS, [high_risk_row]),
                    "application/octet-stream",
                )
            },
        )
        run_id = created.json()["run_id"]
        context = client.get(f"/api/v1/agent/runs/{run_id}/review-context")

    assert created.status_code == 201
    assert created.json()["wait_reason"] == "COMPLIANCE_REVIEW_REQUIRED"
    assert context.status_code == 200
    payload = context.json()
    assert payload["parsed"]["rows"][0]["source_row"] == 2
    assert payload["parsed"]["rows"][0]["values"]["amount"] == 15001
    amount_findings = [item for item in payload["findings"] if item["field"] == "amount"]
    assert amount_findings
    assert all(item["cell_reference"] == "G2" for item in amount_findings)
    assert all(item["finding_id"].endswith(":G2") for item in amount_findings)
    assert payload["policy"]["citations"]
    assert payload["explanation"]["findings"]
