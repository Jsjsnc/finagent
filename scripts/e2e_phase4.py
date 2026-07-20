"""Run the real high-risk human-review flow against local FinAgent services."""

from __future__ import annotations

import argparse
import json
import os
import time
from io import BytesIO

import httpx
from openpyxl import Workbook


def workbook_bytes() -> bytes:
    workbook = Workbook()
    sheet = workbook.active
    sheet.title = "high-risk"
    sheet.append(
        [
            "expense_id",
            "employee_id",
            "department",
            "expense_date",
            "submission_date",
            "expense_type",
            "amount",
            "invoice_number",
            "description",
        ]
    )
    sheet.append(
        [
            "E2E-HIGH-001",
            "EMP-E2E-001",
            "Finance",
            "2026-07-18",
            "2026-07-19",
            "差旅费",
            15001,
            "INV-E2E-001",
            "Synthetic high-risk scenario",
        ]
    )
    stream = BytesIO()
    workbook.save(stream)
    return stream.getvalue()


def require_success(response: httpx.Response) -> dict:
    response.raise_for_status()
    return response.json()


def poll_execution(
    client: httpx.Client,
    task_id: int,
    expected_status: str,
    timeout_seconds: int = 30,
) -> dict:
    deadline = time.monotonic() + timeout_seconds
    last: dict = {}
    while time.monotonic() < deadline:
        response = client.get(f"/api/v1/audit-tasks/{task_id}/agent-execution")
        if response.status_code == 200:
            last = response.json()
            if last["status"] == expected_status:
                return last
            if last["status"] == "FAILED":
                raise RuntimeError(f"Agent execution failed: {last}")
        time.sleep(0.5)
    raise TimeoutError(f"Timed out waiting for {expected_status}; last={last}")


def run(base_url: str, username: str, password: str) -> dict:
    with httpx.Client(base_url=base_url, timeout=20) as client:
        login = require_success(
            client.post(
                "/api/v1/auth/login",
                json={"username": username, "password": password},
            )
        )
        client.headers["Authorization"] = f"Bearer {login['accessToken']}"

        upload = require_success(
            client.post(
                "/api/v1/files",
                files={
                    "file": (
                        "phase4-high-risk.xlsx",
                        workbook_bytes(),
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    )
                },
            )
        )
        task = require_success(
            client.post(
                "/api/v1/audit-tasks",
                json={
                    "fileVersionId": upload["fileVersionId"],
                    "taskName": "Phase 4 high-risk E2E",
                },
            )
        )
        task_id = task["task"]["id"]
        dispatch = require_success(
            client.post(f"/api/v1/audit-tasks/{task_id}/agent-execution")
        )
        waiting = poll_execution(client, task_id, "WAITING_FOR_HUMAN")
        waiting_task = require_success(client.get(f"/api/v1/audit-tasks/{task_id}"))
        review = require_success(
            client.post(
                f"/api/v1/audit-tasks/{task_id}/human-reviews",
                json={
                    "action": "APPROVE",
                    "comment": "Synthetic evidence checked by E2E script",
                    "expectedVersion": waiting_task["task"]["version"],
                },
            )
        )
        completed = poll_execution(client, task_id, "COMPLETED")
        completed_task = require_success(client.get(f"/api/v1/audit-tasks/{task_id}"))
        report = require_success(
            client.get(f"/api/v1/audit-tasks/{task_id}/reports/latest")
        )

    if waiting["waitReason"] != "HIGH_RISK_REVIEW":
        raise AssertionError(waiting)
    if completed_task["task"]["currentState"] != "COMPLETED":
        raise AssertionError(completed_task)
    if completed["stage"] != "REPORT_GENERATED" or report["riskLevel"] != "HIGH":
        raise AssertionError({"execution": completed, "report": report})
    return {
        "fileVersionId": upload["fileVersionId"],
        "auditTaskId": task_id,
        "requestMessageId": dispatch["requestMessageId"],
        "agentRunId": completed["agentRunId"],
        "reviewCommandMessageId": review["commandMessageId"],
        "executionStatus": completed["status"],
        "taskState": completed_task["task"]["currentState"],
        "stage": completed["stage"],
        "riskLevel": report["riskLevel"],
        "reportVersion": report["versionNumber"],
        "reportSha256": report["contentSha256"],
        "evidenceCount": len(report["evidence"]),
        "stateHistory": [item["toState"] for item in completed_task["stateHistory"]],
    }


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--base-url", default="http://localhost:18080")
    parser.add_argument("--username", default="admin")
    parser.add_argument(
        "--password",
        default=os.environ.get("FINAGENT_E2E_PASSWORD"),
    )
    args = parser.parse_args()
    if not args.password:
        raise SystemExit("Set FINAGENT_E2E_PASSWORD or pass --password")
    print(json.dumps(run(args.base_url, args.username, args.password), ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
