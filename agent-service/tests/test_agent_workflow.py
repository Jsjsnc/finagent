from __future__ import annotations

from collections.abc import Callable, Iterator
from decimal import Decimal
from pathlib import Path

import pytest

from app.agent.tools import AgentToolExecutor
from app.services.agent_runs import AgentRunService
from app.tools.expense_schema import KNOWN_EXPENSE_TYPES, ExpenseAuditPolicy, ParseLimits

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


@pytest.fixture
def agent_service(tmp_path: Path) -> Iterator[AgentRunService]:
    service = build_service(tmp_path)
    yield service
    service.close()


def test_low_risk_run_skips_history_and_policy_tools_then_generates_report(
    agent_service: AgentRunService,
    workbook_bytes: Callable[[list[str], list[list[object]], str], bytes],
) -> None:
    response = agent_service.create_run(
        workbook_bytes(HEADERS, [NORMAL_ROW]),
        "normal.xlsx",
    )

    assert response.status == "COMPLETED"
    assert response.stage == "REPORT_GENERATED"
    assert response.risk_level == "LOW"
    assert response.audit_passed is True
    assert response.attempts == {
        "parse_excel": 1,
        "validate_schema": 1,
        "clean_data": 1,
        "detect_rule_anomalies": 1,
        "generate_explanation": 1,
        "generate_report": 1,
    }
    calls = agent_service.list_tool_calls(response.run_id).items
    assert [call.tool_name for call in calls] == [
        "parse_excel",
        "validate_schema",
        "clean_data",
        "detect_rule_anomalies",
        "generate_explanation",
        "generate_report",
    ]
    assert all(call.status == "SUCCEEDED" for call in calls)


def test_invalid_schema_pauses_then_replacement_resumes_from_checkpoint(
    agent_service: AgentRunService,
    workbook_bytes: Callable[[list[str], list[list[object]], str], bytes],
) -> None:
    missing_invoice = workbook_bytes(HEADERS[:-1], [NORMAL_ROW[:-1]])
    waiting = agent_service.create_run(missing_invoice, "missing.xlsx")

    assert waiting.status == "WAITING_FOR_HUMAN"
    assert waiting.stage == "VALIDATED"
    assert waiting.wait_reason == "DATA_CORRECTION_REQUIRED"
    assert len(agent_service.list_tool_calls(waiting.run_id).items) == 2

    replacement = workbook_bytes(HEADERS, [NORMAL_ROW])
    completed = agent_service.resume_run(
        waiting.run_id,
        action="REPLACE_FILE",
        reviewer="reviewer-001",
        comment="Added the required invoice column",
        replacement_content=replacement,
        replacement_file_name="corrected.xlsx",
    )

    assert completed.status == "COMPLETED"
    assert completed.wait_reason is None
    assert completed.file_name == "corrected.xlsx"
    assert completed.file_sha256 != waiting.file_sha256
    assert completed.attempts["parse_excel"] == 2
    assert len(agent_service.list_tool_calls(waiting.run_id).items) == 8
    input_files = list(
        (agent_service.artifacts.root / "runs" / waiting.run_id / "inputs").iterdir()
    )
    assert len(input_files) == 2


def test_high_risk_run_requires_human_approval(
    agent_service: AgentRunService,
    workbook_bytes: Callable[[list[str], list[list[object]], str], bytes],
) -> None:
    high_risk_row = [*NORMAL_ROW]
    high_risk_row[6] = 15001
    waiting = agent_service.create_run(
        workbook_bytes(HEADERS, [high_risk_row]),
        "high-risk.xlsx",
    )

    assert waiting.status == "WAITING_FOR_HUMAN"
    assert waiting.wait_reason == "COMPLIANCE_REVIEW_REQUIRED"
    assert waiting.risk_level == "HIGH"

    completed = agent_service.resume_run(
        waiting.run_id,
        action="APPROVE",
        reviewer="reviewer-001",
        comment="Verified supporting evidence",
    )

    assert completed.status == "COMPLETED"
    assert completed.wait_reason is None
    calls = agent_service.list_tool_calls(waiting.run_id).items
    assert [call.tool_name for call in calls] == [
        "parse_excel",
        "validate_schema",
        "clean_data",
        "detect_rule_anomalies",
        "query_history",
        "retrieve_policy",
        "generate_explanation",
        "generate_report",
    ]
    report = agent_service.get_generated_report(waiting.run_id)
    assert report.risk_level == "HIGH"
    assert any(item.evidence_type == "HUMAN_REVIEW" for item in report.evidence)


def test_compliance_review_records_each_finding_and_controls_final_conclusion(
    agent_service: AgentRunService,
    workbook_bytes: Callable[[list[str], list[list[object]], str], bytes],
) -> None:
    high_risk_row = [*NORMAL_ROW]
    high_risk_row[6] = 15001
    waiting = agent_service.create_run(
        workbook_bytes(HEADERS, [high_risk_row]),
        "review-decisions.xlsx",
    )
    context = agent_service.get_review_context(waiting.run_id)
    finding_ids = [finding.finding_id for finding in context.findings]
    assert finding_ids
    assert all(finding_id is not None for finding_id in finding_ids)

    completed = agent_service.resume_run(
        waiting.run_id,
        action="COMPLETE_REVIEW",
        reviewer="reviewer-001",
        comment="已核对原始凭证，均属于测试误报",
        finding_decisions=[
            {
                "finding_id": finding_id,
                "decision": "FALSE_POSITIVE",
                "comment": "人工核验通过",
            }
            for finding_id in finding_ids
        ],
    )

    report = agent_service.get_generated_report(completed.run_id)
    assert completed.status == "COMPLETED"
    assert report.audit_passed is True
    assert report.anomaly_count == len(finding_ids)
    assert all(finding_id in report.markdown for finding_id in finding_ids)
    assert "FALSE_POSITIVE" in report.markdown


def test_waiting_run_survives_service_restart(
    tmp_path: Path,
    workbook_bytes: Callable[[list[str], list[list[object]], str], bytes],
) -> None:
    high_risk_row = [*NORMAL_ROW]
    high_risk_row[6] = 15001
    first_service = build_service(tmp_path)
    waiting = first_service.create_run(
        workbook_bytes(HEADERS, [high_risk_row]),
        "restart.xlsx",
    )
    first_service.close()

    restarted_service = build_service(tmp_path)
    try:
        restored = restarted_service.get_run(waiting.run_id)
        completed = restarted_service.resume_run(
            waiting.run_id,
            action="APPROVE",
            reviewer="reviewer-after-restart",
        )
    finally:
        restarted_service.close()

    assert restored.status == "WAITING_FOR_HUMAN"
    assert restored.wait_reason == "COMPLIANCE_REVIEW_REQUIRED"
    assert completed.status == "COMPLETED"


def test_invalid_excel_is_a_business_failure_without_retry(
    agent_service: AgentRunService,
) -> None:
    response = agent_service.create_run(b"not an xlsx workbook", "broken.xlsx")

    assert response.status == "FAILED"
    assert response.error is not None
    assert response.error.code == "INVALID_EXCEL_FILE"
    calls = agent_service.list_tool_calls(response.run_id).items
    assert len(calls) == 1
    assert calls[0].attempt == 1
    assert calls[0].error is not None
    assert calls[0].error.retryable is False


def test_transient_tool_failure_retries_then_recovers(
    tmp_path: Path,
    workbook_bytes: Callable[[list[str], list[list[object]], str], bytes],
) -> None:
    tools = FlakyParseExecutor(failures=2)
    service = build_service(tmp_path, tools=tools, max_retries=2)
    try:
        response = service.create_run(
            workbook_bytes(HEADERS, [NORMAL_ROW]),
            "flaky.xlsx",
        )
    finally:
        service.close()

    assert response.status == "COMPLETED"
    assert response.attempts["parse_excel"] == 3
    parse_calls = [
        call
        for call in service.list_tool_calls(response.run_id).items
        if call.tool_name == "parse_excel"
    ]
    assert [call.status for call in parse_calls] == ["FAILED", "FAILED", "SUCCEEDED"]


def test_transient_tool_failure_stops_after_retry_limit(
    tmp_path: Path,
    workbook_bytes: Callable[[list[str], list[list[object]], str], bytes],
) -> None:
    service = build_service(
        tmp_path,
        tools=FlakyParseExecutor(failures=10),
        max_retries=1,
    )
    try:
        response = service.create_run(
            workbook_bytes(HEADERS, [NORMAL_ROW]),
            "timeout.xlsx",
        )
        calls = service.list_tool_calls(response.run_id).items
    finally:
        service.close()

    assert response.status == "FAILED"
    assert response.error is not None
    assert response.error.code == "TRANSIENT_TOOL_ERROR"
    assert len(calls) == 2


def test_external_run_id_is_idempotent(
    tmp_path: Path,
    workbook_bytes: Callable[[list[str], list[list[object]], str], bytes],
) -> None:
    service = build_service(tmp_path)
    content = workbook_bytes(HEADERS, [NORMAL_ROW])
    external_id = "22222222-2222-4222-8222-222222222222"
    try:
        first = service.create_run(
            content,
            "external.xlsx",
            external_run_id=external_id,
        )
        duplicate = service.create_run(
            content,
            "external.xlsx",
            external_run_id=external_id,
        )
        calls = service.list_tool_calls(external_id).items
    finally:
        service.close()

    assert first.run_id == external_id
    assert duplicate.run_id == external_id
    assert duplicate.thread_id == first.thread_id
    assert len(calls) == 6


def build_service(
    tmp_path: Path,
    *,
    tools: AgentToolExecutor | None = None,
    max_retries: int = 2,
) -> AgentRunService:
    active_tools = tools or AgentToolExecutor(
        limits=ParseLimits(),
        policy=ExpenseAuditPolicy(),
    )
    return AgentRunService(
        storage_root=tmp_path / "storage",
        checkpoint_db=tmp_path / "checkpoints.sqlite3",
        max_retries=max_retries,
        tools=active_tools,
    )


class FlakyParseExecutor(AgentToolExecutor):
    def __init__(self, *, failures: int) -> None:
        super().__init__(
            limits=ParseLimits(),
            policy=ExpenseAuditPolicy(high_amount_threshold=Decimal("10000")),
        )
        self.failures = failures
        self.calls = 0

    def parse_excel(self, content: bytes, file_name: str, sheet_name: str | None):
        self.calls += 1
        if self.calls <= self.failures:
            raise TimeoutError("simulated parser timeout")
        return super().parse_excel(content, file_name, sheet_name)
