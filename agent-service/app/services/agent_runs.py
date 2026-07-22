from __future__ import annotations

import sqlite3
from pathlib import Path
from typing import Any
from uuid import NAMESPACE_URL, uuid4, uuid5

from langgraph.checkpoint.sqlite import SqliteSaver
from langgraph.types import Command

from app.agent.artifacts import ArtifactStore
from app.agent.repository import AgentRunRepository
from app.agent.tools import AgentToolExecutor
from app.agent.workflow import build_agent_workflow
from app.core.config import Settings
from app.integration.java_compliance_client import JavaComplianceClient
from app.integration.java_history_client import JavaHistoryClient
from app.llm.provider import build_narrative_provider
from app.schemas.agent import (
    AgentRunError,
    AgentRunResponse,
    ToolCallListResponse,
    ToolCallResponse,
)
from app.schemas.tooling import (
    ExplanationData,
    GeneratedReportData,
    HistoryQueryData,
    ParsedDataset,
    PolicyRetrievalData,
    ReviewContextData,
    RuleDetectionData,
    ToolResult,
)
from app.tools.expense_schema import ExpenseAuditPolicy, ParseLimits
from app.tools.retrieve_policy import PolicyKnowledgeBase


class AgentRunNotFoundError(LookupError):
    pass


class AgentRunConflictError(RuntimeError):
    pass


class AgentRunValidationError(ValueError):
    pass


class AgentRunService:
    def __init__(
        self,
        *,
        storage_root: str | Path,
        checkpoint_db: str | Path,
        max_retries: int,
        tools: AgentToolExecutor,
    ) -> None:
        database_path = Path(checkpoint_db).resolve()
        database_path.parent.mkdir(parents=True, exist_ok=True)
        self.artifacts = ArtifactStore(storage_root)
        self.repository = AgentRunRepository(database_path)
        self.repository.setup()
        self._checkpoint_connection = sqlite3.connect(
            database_path,
            check_same_thread=False,
            timeout=30,
        )
        self._checkpointer = SqliteSaver(self._checkpoint_connection)
        self._checkpointer.setup()
        self._graph = build_agent_workflow(
            artifacts=self.artifacts,
            repository=self.repository,
            tools=tools,
            max_retries=max_retries,
            checkpointer=self._checkpointer,
        )

    @classmethod
    def from_settings(cls, settings: Settings) -> AgentRunService:
        history_client = JavaHistoryClient(
            base_url=settings.java_service_base_url,
            service_token=settings.internal_service_token,
        )
        tools = AgentToolExecutor(
            limits=ParseLimits(
                max_size_bytes=settings.max_excel_size_bytes,
                max_rows=settings.max_excel_rows,
            ),
            policy=ExpenseAuditPolicy(
                high_amount_threshold=settings.high_amount_threshold,
                default_currency=settings.default_currency,
            ),
            history_query=history_client.query,
            policy_knowledge_base=PolicyKnowledgeBase(settings.policy_root),
            narrative_provider=build_narrative_provider(
                provider=settings.llm_provider,
                base_url=settings.llm_base_url,
                api_key=settings.llm_api_key,
                model=settings.llm_model,
            ),
            compliance_client=JavaComplianceClient(
                base_url=settings.java_service_base_url,
                service_token=settings.internal_service_token,
            ),
        )
        return cls(
            storage_root=settings.agent_storage_root,
            checkpoint_db=settings.agent_checkpoint_db,
            max_retries=settings.agent_max_retries,
            tools=tools,
        )

    def create_run(
        self,
        content: bytes,
        file_name: str,
        *,
        sheet_name: str | None = None,
        external_run_id: str | None = None,
        audit_task_id: int | None = None,
        organization_id: int | None = None,
    ) -> AgentRunResponse:
        run_id = external_run_id or str(uuid4())
        existing = self.repository.get_run(run_id)
        if existing is not None:
            return self.get_run(run_id)
        thread_id = (
            str(uuid5(NAMESPACE_URL, f"finagent-agent-thread:{run_id}"))
            if external_run_id
            else str(uuid4())
        )
        file_ref, digest = self.artifacts.save_upload(run_id, file_name, content)
        state: dict[str, Any] = {
            "run_id": run_id,
            "thread_id": thread_id,
            "status": "RUNNING",
            "stage": "UPLOADED",
            "file_name": Path(file_name).name or "upload.xlsx",
            "file_sha256": digest,
            "file_ref": file_ref,
            "sheet_name": sheet_name,
            "audit_task_id": audit_task_id,
            "organization_id": organization_id,
            "attempts": {},
            "retry_counts": {},
            "artifacts": {},
            "wait_reason": None,
            "last_error": None,
        }
        self.repository.create_run(state)
        self._invoke_and_sync(run_id, thread_id, state)
        return self.get_run(run_id)

    def get_run(self, run_id: str) -> AgentRunResponse:
        row = self._required_run(run_id)
        values = self._state_values(row["thread_id"])
        error = None
        if row.get("error_code"):
            error = AgentRunError(
                code=row["error_code"],
                message=row["error_message"],
                retryable=bool(row["error_retryable"]),
            )
        return AgentRunResponse(
            run_id=row["run_id"],
            thread_id=row["thread_id"],
            status=row["status"],
            stage=row["stage"],
            file_name=row["file_name"],
            file_sha256=row["file_sha256"],
            sheet_name=row["sheet_name"],
            risk_level=row["risk_level"],
            audit_passed=(bool(row["audit_passed"]) if row["audit_passed"] is not None else None),
            wait_reason=row["wait_reason"],
            attempts=values.get("attempts", {}),
            artifacts=values.get("artifacts", {}),
            error=error,
            created_at=row["created_at"],
            updated_at=row["updated_at"],
            completed_at=row["completed_at"],
        )

    def resume_run(
        self,
        run_id: str,
        *,
        action: str,
        reviewer: str,
        comment: str | None = None,
        finding_decisions: list[dict[str, str | None]] | None = None,
        replacement_content: bytes | None = None,
        replacement_file_name: str | None = None,
        sheet_name: str | None = None,
    ) -> AgentRunResponse:
        row = self._required_run(run_id)
        if row["status"] != "WAITING_FOR_HUMAN":
            raise AgentRunConflictError("Only a run waiting for human input can be resumed")
        action = action.upper()
        wait_reason = row["wait_reason"]
        payload: dict[str, Any] = {
            "action": action,
            "reviewer": reviewer,
            "comment": comment,
            "finding_decisions": finding_decisions or [],
        }
        if wait_reason == "DATA_CORRECTION_REQUIRED":
            if action == "REJECT":
                pass
            elif action == "REPLACE_FILE":
                if replacement_content is None or not replacement_file_name:
                    raise AgentRunValidationError("REPLACE_FILE requires a replacement_file upload")
                file_ref, digest = self.artifacts.save_upload(
                    run_id,
                    replacement_file_name,
                    replacement_content,
                )
                payload.update(
                    file_ref=file_ref,
                    file_sha256=digest,
                    file_name=Path(replacement_file_name).name,
                    sheet_name=sheet_name,
                )
            else:
                raise AgentRunValidationError("Data correction accepts only REPLACE_FILE or REJECT")
        elif wait_reason in {"HIGH_RISK_REVIEW", "COMPLIANCE_REVIEW_REQUIRED"}:
            if action not in {"APPROVE", "REJECT", "COMPLETE_REVIEW"}:
                raise AgentRunValidationError(
                    "Compliance review accepts COMPLETE_REVIEW, APPROVE or REJECT"
                )
            if replacement_content is not None:
                raise AgentRunValidationError("High-risk review does not accept a replacement file")
        else:  # pragma: no cover - persistence invariant
            raise AgentRunConflictError("Run has no supported human wait reason")

        self._invoke_and_sync(
            run_id,
            row["thread_id"],
            Command(resume=payload),
        )
        return self.get_run(run_id)

    def list_tool_calls(self, run_id: str) -> ToolCallListResponse:
        self._required_run(run_id)
        items = []
        for row in self.repository.list_tool_calls(run_id):
            error = None
            if row["error_code"]:
                error = AgentRunError(
                    code=row["error_code"],
                    message=row["error_message"],
                    retryable=bool(row["error_retryable"]),
                )
            items.append(
                ToolCallResponse(
                    sequence=row["sequence_no"],
                    tool_name=row["tool_name"],
                    attempt=row["attempt"],
                    status=row["status"],
                    duration_ms=row["duration_ms"],
                    input_ref=row["input_ref"],
                    output_ref=row["output_ref"],
                    error=error,
                    started_at=row["started_at"],
                    finished_at=row["finished_at"],
                )
            )
        return ToolCallListResponse(run_id=run_id, items=items)

    def get_generated_report(self, run_id: str) -> GeneratedReportData:
        row = self._required_run(run_id)
        values = self._state_values(row["thread_id"])
        report_ref = values.get("report_ref")
        if not report_ref:
            raise AgentRunConflictError("Agent run has not generated a report")
        result = ToolResult[GeneratedReportData].model_validate(
            self.artifacts.read_json(report_ref)
        )
        if result.data is None:  # pragma: no cover - workflow invariant
            raise AgentRunConflictError("Generated report artifact has no data")
        return result.data

    def get_review_context(self, run_id: str) -> ReviewContextData:
        row = self._required_run(run_id)
        values = self._state_values(row["thread_id"])
        parsed_result = self._artifact_result(values.get("parsed_ref"), ParsedDataset)
        validation_result = self._artifact_result(
            values.get("artifacts", {}).get("validate_schema"),
            Any,
        )
        anomaly_result = self._artifact_result(values.get("anomaly_ref"), RuleDetectionData)
        return ReviewContextData(
            file_name=values.get("file_name") or row["file_name"],
            file_sha256=values.get("file_sha256") or row["file_sha256"],
            parsed=parsed_result.data if parsed_result else None,
            validation_issues=validation_result.issues if validation_result else [],
            findings=anomaly_result.issues if anomaly_result else [],
            history=self._artifact_data(values.get("history_ref"), HistoryQueryData),
            policy=self._artifact_data(values.get("policy_ref"), PolicyRetrievalData),
            explanation=self._artifact_data(values.get("explanation_ref"), ExplanationData),
        )

    def _artifact_result(self, reference: str | None, model: Any) -> ToolResult[Any] | None:
        if not reference:
            return None
        return ToolResult[model].model_validate(self.artifacts.read_json(reference))

    def _artifact_data(self, reference: str | None, model: Any) -> Any:
        result = self._artifact_result(reference, model)
        return result.data if result else None

    def close(self) -> None:
        self.repository.close()
        self._checkpoint_connection.close()

    def _invoke_and_sync(self, run_id: str, thread_id: str, graph_input: Any) -> None:
        config = self._config(thread_id)
        try:
            self._graph.invoke(graph_input, config=config)
            values = dict(self._graph.get_state(config).values)
            self.repository.sync_run(run_id, values)
        except Exception as exception:
            self.repository.fail_run(run_id, "WORKFLOW_EXECUTION_ERROR", str(exception))
            raise

    def _state_values(self, thread_id: str) -> dict[str, Any]:
        return dict(self._graph.get_state(self._config(thread_id)).values)

    def _required_run(self, run_id: str) -> dict[str, Any]:
        row = self.repository.get_run(run_id)
        if row is None:
            raise AgentRunNotFoundError(f"Agent run not found: {run_id}")
        return row

    @staticmethod
    def _config(thread_id: str) -> dict[str, dict[str, str]]:
        return {"configurable": {"thread_id": thread_id}}
