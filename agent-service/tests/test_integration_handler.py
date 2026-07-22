from __future__ import annotations

import asyncio
from collections.abc import Callable
from datetime import UTC, datetime
from hashlib import sha256
from pathlib import Path

from app.agent.tools import AgentToolExecutor
from app.integration.handler import AgentRequestHandler
from app.integration.java_file_client import DownloadedFile, JavaFileDownloadError
from app.integration.models import AgentExecutionRequestEvent, AgentResumeRequestEvent
from app.integration.repository import IntegrationMessageRepository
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


def test_handler_runs_agent_once_for_duplicate_request(
    tmp_path: Path,
    workbook_bytes: Callable[[list[str], list[list[object]], str], bytes],
) -> None:
    content = workbook_bytes(HEADERS, [NORMAL_ROW])
    file_client = FakeFileClient(content)
    service = build_service(tmp_path)
    handler = build_handler(tmp_path, service, file_client)
    request = request_event(content)
    try:
        first = asyncio.run(handler.handle(request))
        duplicate = asyncio.run(handler.handle(request))
    finally:
        service.close()

    assert first.status == "COMPLETED"
    assert first.stage == "REPORT_GENERATED"
    assert first.agent_run_id == request.message_id
    assert first.command_message_id == request.message_id
    assert first.report is not None
    assert duplicate == first
    assert file_client.calls == 1


def test_resume_command_continues_same_high_risk_run_once(
    tmp_path: Path,
    workbook_bytes: Callable[[list[str], list[list[object]], str], bytes],
) -> None:
    high_risk_row = [*NORMAL_ROW]
    high_risk_row[6] = 15001
    content = workbook_bytes(HEADERS, [high_risk_row])
    service = build_service(tmp_path)
    handler = build_handler(tmp_path, service, FakeFileClient(content))
    initial = request_event(content)
    try:
        waiting = asyncio.run(handler.handle(initial))
        resume = AgentResumeRequestEvent(
            schema_version="1.0",
            message_id="33333333-3333-4333-8333-333333333333",
            event_type="AUDIT_AGENT_RESUME_REQUESTED",
            occurred_at=datetime.now(UTC),
            correlation_id="correlation-002",
            request_message_id=initial.message_id,
            audit_task_id=initial.audit_task_id,
            organization_id=initial.organization_id,
            agent_run_id=initial.message_id,
            action="APPROVE",
            reviewer_id=200,
            reviewer_name="reviewer-001",
            comment="Evidence checked",
        )
        completed = asyncio.run(handler.handle_resume(resume))
        duplicate = asyncio.run(handler.handle_resume(resume))
        calls = service.list_tool_calls(initial.message_id).items
    finally:
        service.close()

    assert waiting.status == "WAITING_FOR_HUMAN"
    assert completed.status == "COMPLETED"
    assert completed.stage == "REPORT_GENERATED"
    assert completed.command_message_id == resume.message_id
    assert completed.request_message_id == initial.message_id
    assert completed.report is not None
    assert duplicate == completed
    assert len(calls) == 8


def test_handler_persists_structured_file_download_failure(
    tmp_path: Path,
) -> None:
    file_client = FailingFileClient()
    service = build_service(tmp_path)
    handler = build_handler(tmp_path, service, file_client)
    request = request_event(b"expected file")
    try:
        result = asyncio.run(handler.handle(request))
        duplicate = asyncio.run(handler.handle(request))
    finally:
        service.close()

    assert result.status == "FAILED"
    assert result.stage == "UPLOADED"
    assert result.error is not None
    assert result.error.code == "JAVA_FILE_DOWNLOAD_TIMEOUT"
    assert result.error.retryable is True
    assert duplicate == result
    assert file_client.calls == 1


def test_message_contract_uses_camel_case_json() -> None:
    request = request_event(b"content")

    payload = request.model_dump(by_alias=True, mode="json")
    restored = AgentExecutionRequestEvent.model_validate(payload)

    assert payload["schemaVersion"] == "1.0"
    assert payload["fileVersionId"] == 30
    assert "file_version_id" not in payload
    assert restored == request


def test_resume_contract_normalizes_nested_finding_decisions() -> None:
    payload = {
        "schemaVersion": "1.0",
        "messageId": "33333333-3333-4333-8333-333333333333",
        "eventType": "AUDIT_AGENT_RESUME_REQUESTED",
        "occurredAt": datetime.now(UTC).isoformat(),
        "correlationId": "correlation-002",
        "requestMessageId": "11111111-1111-4111-8111-111111111111",
        "auditTaskId": 501,
        "organizationId": 10,
        "agentRunId": "11111111-1111-4111-8111-111111111111",
        "action": "COMPLETE_REVIEW",
        "reviewerId": 200,
        "reviewerName": "reviewer-001",
        "comment": "Evidence checked",
        "findingDecisions": [
            {
                "findingId": "NON_POSITIVE_AMOUNT:expenses:G2",
                "decision": "CONFIRMED",
                "comment": "Source cell checked",
            }
        ],
    }

    restored = AgentResumeRequestEvent.model_validate(payload)

    assert restored.finding_decisions[0].finding_id == (
        "NON_POSITIVE_AMOUNT:expenses:G2"
    )
    assert restored.finding_decisions[0].decision == "CONFIRMED"
    assert restored.model_dump(by_alias=True, mode="json")["findingDecisions"] == (
        payload["findingDecisions"]
    )


def build_service(tmp_path: Path) -> AgentRunService:
    return AgentRunService(
        storage_root=tmp_path / "storage",
        checkpoint_db=tmp_path / "agent.sqlite3",
        max_retries=2,
        tools=AgentToolExecutor(
            limits=ParseLimits(),
            policy=ExpenseAuditPolicy(),
        ),
    )


def build_handler(
    tmp_path: Path,
    service: AgentRunService,
    file_client,
) -> AgentRequestHandler:
    return AgentRequestHandler(
        agent_runs=service,
        file_client=file_client,
        repository=IntegrationMessageRepository(tmp_path / "agent.sqlite3"),
    )


def request_event(content: bytes) -> AgentExecutionRequestEvent:
    return AgentExecutionRequestEvent(
        schema_version="1.0",
        message_id="11111111-1111-4111-8111-111111111111",
        event_type="AUDIT_AGENT_REQUESTED",
        occurred_at=datetime.now(UTC),
        correlation_id="correlation-001",
        audit_task_id=501,
        file_version_id=30,
        organization_id=10,
        requested_by=100,
        original_file_name="expenses.xlsx",
        file_sha256=sha256(content).hexdigest(),
    )


class FakeFileClient:
    def __init__(self, content: bytes) -> None:
        self.content = content
        self.calls = 0

    async def download(
        self,
        file_version_id: int,
        *,
        expected_file_name: str,
        expected_sha256: str,
    ) -> DownloadedFile:
        self.calls += 1
        assert file_version_id == 30
        assert expected_sha256 == sha256(self.content).hexdigest()
        return DownloadedFile(
            content=self.content,
            file_name=expected_file_name,
            sha256=expected_sha256,
        )


class FailingFileClient:
    def __init__(self) -> None:
        self.calls = 0

    async def download(self, *args, **kwargs):
        self.calls += 1
        raise JavaFileDownloadError(
            "JAVA_FILE_DOWNLOAD_TIMEOUT",
            "simulated timeout",
            retryable=True,
        )
