"""Run the real expense-compliance human-review flow against local services."""

from __future__ import annotations

import argparse
import json
import os
import time
from pathlib import Path

import httpx

DEMO_WORKBOOK = (
    Path(__file__).resolve().parents[1]
    / "data"
    / "synthetic"
    / "synthetic_expense_audit_cases.xlsx"
)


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

        settings = require_success(
            client.get("/api/v1/system-settings/compliance")
        )
        setting_values = {item["key"]: item["value"] for item in settings}
        if setting_values.get("submission_deadline_days") != "30":
            raise AssertionError(setting_values)
        roles = require_success(client.get("/api/v1/access-management/roles"))
        admin_role = next(role for role in roles if role["code"] == "ADMIN")
        admin_permissions = {item["code"] for item in admin_role["permissions"]}
        required_permissions = {
            "policy:read",
            "policy:manage",
            "setting:read",
            "setting:manage",
        }
        if not required_permissions <= admin_permissions:
            raise AssertionError(sorted(admin_permissions))

        policies = require_success(client.get("/api/v1/policies"))
        policy = next(
            (item for item in policies if item["policyCode"] == "E2E-EXPENSE-POLICY"),
            None,
        )
        if policy is None:
            policy = require_success(
                client.post(
                    "/api/v1/policies",
                    json={
                        "policyCode": "E2E-EXPENSE-POLICY",
                        "title": "合成费用报销管理制度",
                        "category": "费用报销",
                        "contentMarkdown": (
                            "# 合成费用报销管理制度\n\n"
                            "## 发票与票据\n"
                            "报销必须提交有效发票，发票号码和票据状态应可核对。\n\n"
                            "## 提交期限\n"
                            "费用应在发生后30天内提交；逾期必须说明原因。\n\n"
                            "## 费用标准\n"
                            "住宿费、业务招待和餐饮费按系统配置限额执行。\n\n"
                            "## 日期与金额\n"
                            "费用日期不得晚于提交日期，报销金额必须为正数。\n\n"
                            "## 重复与拆分\n"
                            "不得重复报销，也不得拆分费用规避限额；关联记录应合并审核。"
                        ),
                        "effectiveFrom": "2026-07-01",
                        "expiresOn": None,
                        "changeSummary": "E2E 合成制度首次发布",
                        "status": "PUBLISHED",
                    },
                )
            )

        upload = require_success(
            client.post(
                "/api/v1/files",
                files={
                    "file": (
                        DEMO_WORKBOOK.name,
                        DEMO_WORKBOOK.read_bytes(),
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
                    "taskName": "费用报销合规预审 E2E",
                },
            )
        )
        task_id = task["task"]["id"]
        dispatch = require_success(
            client.post(f"/api/v1/audit-tasks/{task_id}/agent-execution")
        )
        waiting = poll_execution(client, task_id, "WAITING_FOR_HUMAN")
        waiting_task = require_success(client.get(f"/api/v1/audit-tasks/{task_id}"))
        review_context = require_success(
            client.get(f"/api/v1/audit-tasks/{task_id}/agent-execution/review-context")
        )
        findings = review_context["findings"]
        expected_cells = {
            "H3",
            "E4",
            "G5",
            "D6",
            "G7",
            "H8",
            "H9",
            "G10",
            "G11",
        }
        actual_cells = {finding["cell_reference"] for finding in findings}
        if actual_cells != expected_cells:
            raise AssertionError(
                {"expectedCells": sorted(expected_cells), "actualCells": sorted(actual_cells)}
            )
        policy_citations = review_context["policy"]["citations"]
        if not policy_citations or not all(
            item["policy_id"] == "E2E-EXPENSE-POLICY"
            for item in policy_citations
        ):
            raise AssertionError(policy_citations)
        review = require_success(
            client.post(
                f"/api/v1/audit-tasks/{task_id}/human-reviews",
                json={
                    "action": "COMPLETE_REVIEW",
                    "comment": "已逐项核对合成报销明细，确认异常并生成预审报告",
                    "expectedVersion": waiting_task["task"]["version"],
                    "findingDecisions": [
                        {
                            "findingId": finding["finding_id"],
                            "decision": "CONFIRMED",
                            "comment": "E2E 已核对原始单元格",
                        }
                        for finding in findings
                    ],
                },
            )
        )
        completed = poll_execution(client, task_id, "COMPLETED")
        completed_task = require_success(client.get(f"/api/v1/audit-tasks/{task_id}"))
        report = require_success(
            client.get(f"/api/v1/audit-tasks/{task_id}/reports/latest")
        )

    if waiting["waitReason"] != "COMPLIANCE_REVIEW_REQUIRED":
        raise AssertionError(waiting)
    if completed_task["task"]["currentState"] != "COMPLETED":
        raise AssertionError(completed_task)
    if (
        completed["stage"] != "REPORT_GENERATED"
        or report["riskLevel"] != "HIGH"
        or report["anomalyCount"] != 9
    ):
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
        "anomalyCount": report["anomalyCount"],
        "findingCells": sorted(actual_cells),
        "reviewAction": review["action"],
        "policyCode": policy["policyCode"],
        "policyCitationIds": [item["citation_id"] for item in policy_citations],
        "settingCount": len(settings),
        "adminPermissionCount": len(admin_permissions),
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
    print(
        json.dumps(
            run(args.base_url, args.username, args.password),
            ensure_ascii=False,
            indent=2,
        )
    )


if __name__ == "__main__":
    main()
