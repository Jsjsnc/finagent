"""Verify the deployed FinAgent entry points and the asynchronous audit workflow."""

from __future__ import annotations

import argparse
import json
import os
from datetime import UTC, datetime
from pathlib import Path
from typing import Any

import httpx
from e2e_phase4 import run as run_high_risk_workflow


def require_http_200(client: httpx.Client, url: str) -> dict[str, Any]:
    started_at = datetime.now(UTC)
    response = client.get(url)
    response.raise_for_status()
    return {
        "url": url,
        "statusCode": response.status_code,
        "elapsedMs": round((datetime.now(UTC) - started_at).total_seconds() * 1000, 3),
    }


def run_smoke(
    frontend_url: str,
    java_base_url: str,
    agent_base_url: str,
    username: str,
    password: str,
) -> dict[str, Any]:
    frontend_url = frontend_url.rstrip("/")
    java_base_url = java_base_url.rstrip("/")
    agent_base_url = agent_base_url.rstrip("/")
    with httpx.Client(timeout=20) as client:
        health_checks = {
            "frontend": require_http_200(client, frontend_url),
            "javaViaFrontendProxy": require_http_200(
                client, f"{frontend_url}/api/v1/health"
            ),
            "javaActuator": require_http_200(client, f"{java_base_url}/actuator/health"),
            "javaOpenApi": require_http_200(client, f"{java_base_url}/v3/api-docs"),
            "pythonAgent": require_http_200(client, f"{agent_base_url}/api/v1/health"),
            "pythonOpenApi": require_http_200(client, f"{agent_base_url}/openapi.json"),
        }

    workflow = run_high_risk_workflow(java_base_url, username, password)
    return {
        "schemaVersion": "finagent.deployment-smoke.v1",
        "executedAt": datetime.now(UTC).isoformat(),
        "healthChecks": health_checks,
        "workflow": workflow,
    }


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--frontend-url", default="http://localhost:5173")
    parser.add_argument("--java-base-url", default="http://localhost:8080")
    parser.add_argument("--agent-base-url", default="http://localhost:8000")
    parser.add_argument("--username", default="admin")
    parser.add_argument("--password", default=os.environ.get("FINAGENT_E2E_PASSWORD"))
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    if not args.password:
        raise SystemExit("Set FINAGENT_E2E_PASSWORD or pass --password")

    result = run_smoke(
        frontend_url=args.frontend_url,
        java_base_url=args.java_base_url,
        agent_base_url=args.agent_base_url,
        username=args.username,
        password=args.password,
    )
    content = json.dumps(result, ensure_ascii=False, indent=2) + "\n"
    if args.output:
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(content, encoding="utf-8")
    print(content, end="")


if __name__ == "__main__":
    main()
