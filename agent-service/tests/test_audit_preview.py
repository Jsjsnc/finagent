from __future__ import annotations

from collections.abc import Callable
from datetime import date

from app.services.audit_preview import run_audit_preview

HEADERS = [
    "报销单号",
    "员工编号",
    "部门",
    "费用日期",
    "提交日期",
    "费用类型",
    "金额（元）",
    "发票号码",
]


def test_audit_preview_completes_normal_file(
    workbook_bytes: Callable[[list[str], list[list[object]], str], bytes],
) -> None:
    content = workbook_bytes(
        HEADERS,
        [["BX001", "E001", "财务部", date(2026, 7, 1), date(2026, 7, 2), "交通费", 86.5, "FP001"]],
    )

    response = run_audit_preview(content, "normal.xlsx")

    assert response.execution_success is True
    assert response.audit_passed is True
    assert response.stopped_after is None
    assert response.cleaning is not None
    assert response.anomaly_detection is not None
    assert response.anomaly_detection.data is not None
    assert response.anomaly_detection.data.risk_level == "LOW"


def test_audit_preview_stops_after_invalid_schema(
    workbook_bytes: Callable[[list[str], list[list[object]], str], bytes],
) -> None:
    headers_without_invoice = HEADERS[:-1]
    content = workbook_bytes(
        headers_without_invoice,
        [["BX001", "E001", "财务部", "invalid-date", "2026-07-02", "交通费", "bad"]],
    )

    response = run_audit_preview(content, "invalid.xlsx")

    assert response.execution_success is True
    assert response.audit_passed is False
    assert response.stopped_after == "validate_schema"
    assert response.validation is not None
    assert response.validation.data is not None
    assert response.validation.data.valid is False
    assert response.cleaning is None
    assert response.anomaly_detection is None


def test_audit_preview_executes_rules_for_structurally_valid_anomalies(
    workbook_bytes: Callable[[list[str], list[list[object]], str], bytes],
) -> None:
    content = workbook_bytes(
        HEADERS,
        [
            ["BX001", "E001", "财务部", "2026-07-03", "2026-07-02", "交通费", 15001, "FP001"],
            ["BX001", "E002", "销售部", "2026-07-01", "2026-07-02", "住宿费", 680, "FP001"],
        ],
    )

    response = run_audit_preview(content, "anomalies.xlsx")

    assert response.execution_success is True
    assert response.audit_passed is False
    assert response.anomaly_detection is not None
    assert response.anomaly_detection.data is not None
    assert response.anomaly_detection.data.risk_level == "HIGH"
    assert response.anomaly_detection.data.counts_by_code["HIGH_AMOUNT"] == 1
    assert response.anomaly_detection.data.counts_by_code["DUPLICATE_INVOICE_NUMBER"] == 2
