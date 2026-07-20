from __future__ import annotations

from collections.abc import Callable
from datetime import date
from io import BytesIO

from fastapi.testclient import TestClient

from app.main import app


def test_parse_excel_endpoint_returns_canonical_dataset(
    workbook_bytes: Callable[[list[str], list[list[object]], str], bytes],
) -> None:
    content = workbook_bytes(
        ["报销单号", "员工编号", "部门", "费用日期", "费用类型", "金额（元）", "发票号码"],
        [["BX001", "E001", "财务部", date(2026, 7, 1), "交通费", 86.5, "FP001"]],
    )

    with TestClient(app) as client:
        response = client.post(
            "/api/v1/tools/parse-excel",
            files={
                "file": (
                    "expenses.xlsx",
                    BytesIO(content),
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                )
            },
        )

    assert response.status_code == 200
    payload = response.json()
    assert payload["success"] is True
    assert payload["data"]["columns"] == [
        "expense_id",
        "employee_id",
        "department",
        "expense_date",
        "expense_type",
        "amount",
        "invoice_number",
    ]


def test_audit_preview_endpoint_stops_on_missing_column(
    workbook_bytes: Callable[[list[str], list[list[object]], str], bytes],
) -> None:
    content = workbook_bytes(
        ["报销单号", "员工编号", "部门", "费用日期", "费用类型", "金额（元）"],
        [["BX001", "E001", "财务部", "2026-07-01", "交通费", 86.5]],
    )

    with TestClient(app) as client:
        response = client.post(
            "/api/v1/tools/audit-preview",
            files={"file": ("missing.xlsx", content, "application/octet-stream")},
        )

    assert response.status_code == 200
    payload = response.json()
    assert payload["execution_success"] is True
    assert payload["audit_passed"] is False
    assert payload["stopped_after"] == "validate_schema"
    assert payload["cleaning"] is None
