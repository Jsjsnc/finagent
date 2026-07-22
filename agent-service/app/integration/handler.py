from __future__ import annotations

import asyncio
from datetime import UTC, datetime
from uuid import NAMESPACE_URL, uuid5

from app.integration.java_file_client import JavaFileClient, JavaFileDownloadError
from app.integration.models import (
    AgentExecutionError,
    AgentExecutionRequestEvent,
    AgentExecutionResultEvent,
    AgentReportPayload,
    AgentResumeRequestEvent,
)
from app.integration.repository import IntegrationMessageRepository
from app.schemas.agent import AgentRunResponse
from app.services.agent_runs import AgentRunService


class AgentRequestHandler:
    def __init__(
        self,
        *,
        agent_runs: AgentRunService,
        file_client: JavaFileClient,
        repository: IntegrationMessageRepository,
    ) -> None:
        self.agent_runs = agent_runs
        self.file_client = file_client
        self.repository = repository
        self.repository.setup()

    async def handle(
        self,
        request: AgentExecutionRequestEvent,
    ) -> AgentExecutionResultEvent:
        existing = self.repository.find_result(request.message_id)
        if existing is not None:
            return existing

        try:
            downloaded = await self.file_client.download(
                request.file_version_id,
                expected_file_name=request.original_file_name,
                expected_sha256=request.file_sha256,
            )
            run = await asyncio.to_thread(
                self.agent_runs.create_run,
                downloaded.content,
                downloaded.file_name,
                external_run_id=request.message_id,
                audit_task_id=request.audit_task_id,
                organization_id=request.organization_id,
            )
            result = self._from_run(
                command_message_id=request.message_id,
                request_message_id=request.message_id,
                correlation_id=request.correlation_id,
                audit_task_id=request.audit_task_id,
                organization_id=request.organization_id,
                run=run,
            )
        except JavaFileDownloadError as exception:
            result = self._failed(
                request,
                code=exception.code,
                message=str(exception),
                retryable=exception.retryable,
            )
        except Exception as exception:  # noqa: BLE001 - integration boundary
            result = self._failed(
                request,
                code="AGENT_REQUEST_PROCESSING_FAILED",
                message=str(exception) or exception.__class__.__name__,
                retryable=False,
            )
        return self.repository.save_result(request.message_id, result)

    async def handle_resume(
        self,
        request: AgentResumeRequestEvent,
    ) -> AgentExecutionResultEvent:
        existing = self.repository.find_result(request.message_id)
        if existing is not None:
            return existing
        try:
            run = await asyncio.to_thread(
                self.agent_runs.resume_run,
                request.agent_run_id,
                action=request.action,
                reviewer=request.reviewer_name,
                comment=request.comment,
                finding_decisions=[
                    item.model_dump(mode="json")
                    for item in request.finding_decisions
                ],
            )
            result = self._from_run(
                command_message_id=request.message_id,
                request_message_id=request.request_message_id,
                correlation_id=request.correlation_id,
                audit_task_id=request.audit_task_id,
                organization_id=request.organization_id,
                run=run,
            )
        except Exception as exception:  # noqa: BLE001 - integration boundary
            result = self._failed_values(
                command_message_id=request.message_id,
                request_message_id=request.request_message_id,
                correlation_id=request.correlation_id,
                audit_task_id=request.audit_task_id,
                organization_id=request.organization_id,
                agent_run_id=request.agent_run_id,
                code="AGENT_RESUME_PROCESSING_FAILED",
                message=str(exception) or exception.__class__.__name__,
                retryable=False,
            )
        return self.repository.save_result(request.message_id, result)

    def _from_run(
        self,
        *,
        command_message_id: str,
        request_message_id: str,
        correlation_id: str,
        audit_task_id: int,
        organization_id: int,
        run: AgentRunResponse,
    ) -> AgentExecutionResultEvent:
        error = None
        if run.error is not None:
            error = AgentExecutionError(
                code=run.error.code,
                message=run.error.message,
                retryable=run.error.retryable,
            )
        report = None
        if run.stage == "REPORT_GENERATED":
            report = AgentReportPayload.model_validate(
                self.agent_runs.get_generated_report(run.run_id).model_dump(mode="json")
            )
        return AgentExecutionResultEvent(
            message_id=self._result_message_id(command_message_id),
            occurred_at=datetime.now(UTC),
            correlation_id=correlation_id,
            request_message_id=request_message_id,
            command_message_id=command_message_id,
            audit_task_id=audit_task_id,
            organization_id=organization_id,
            agent_run_id=run.run_id,
            status=run.status,
            stage=run.stage,
            risk_level=run.risk_level,
            audit_passed=run.audit_passed,
            wait_reason=run.wait_reason,
            error=error,
            report=report,
        )

    def _failed(
        self,
        request: AgentExecutionRequestEvent,
        *,
        code: str,
        message: str,
        retryable: bool,
    ) -> AgentExecutionResultEvent:
        return self._failed_values(
            command_message_id=request.message_id,
            request_message_id=request.message_id,
            correlation_id=request.correlation_id,
            audit_task_id=request.audit_task_id,
            organization_id=request.organization_id,
            agent_run_id=None,
            code=code,
            message=message,
            retryable=retryable,
        )

    def _failed_values(
        self,
        *,
        command_message_id: str,
        request_message_id: str,
        correlation_id: str,
        audit_task_id: int,
        organization_id: int,
        agent_run_id: str | None,
        code: str,
        message: str,
        retryable: bool,
    ) -> AgentExecutionResultEvent:
        return AgentExecutionResultEvent(
            message_id=self._result_message_id(command_message_id),
            occurred_at=datetime.now(UTC),
            correlation_id=correlation_id,
            request_message_id=request_message_id,
            command_message_id=command_message_id,
            audit_task_id=audit_task_id,
            organization_id=organization_id,
            agent_run_id=agent_run_id,
            status="FAILED",
            stage="UPLOADED",
            error=AgentExecutionError(code=code, message=message, retryable=retryable),
        )

    @staticmethod
    def _result_message_id(request_message_id: str) -> str:
        return str(
            uuid5(
                NAMESPACE_URL,
                f"finagent-agent-result:{request_message_id}",
            )
        )
