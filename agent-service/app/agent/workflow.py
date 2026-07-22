from __future__ import annotations

from collections.abc import Callable
from datetime import UTC, datetime
from time import perf_counter
from typing import Any

from langgraph.graph import END, START, StateGraph
from langgraph.types import interrupt

from app.agent.artifacts import ArtifactStore
from app.agent.repository import AgentRunRepository
from app.agent.state import AgentState
from app.agent.tools import AgentToolExecutor
from app.schemas.tooling import (
    CleanedDataset,
    ExplanationData,
    HistoryQueryData,
    ParsedDataset,
    PolicyRetrievalData,
    RuleDetectionData,
    ToolError,
    ToolMetrics,
    ToolResult,
)

ToolOperation = Callable[[], ToolResult[Any]]


def build_agent_workflow(
    *,
    artifacts: ArtifactStore,
    repository: AgentRunRepository,
    tools: AgentToolExecutor,
    max_retries: int,
    checkpointer: Any,
) -> Any:
    graph = StateGraph(AgentState)

    def parse_node(state: AgentState) -> dict[str, Any]:
        result, updates = execute_tool(
            state,
            tool_name="parse_excel",
            input_ref=state["file_ref"],
            operation=lambda: tools.parse_excel(
                artifacts.read_bytes(state["file_ref"]),
                state["file_name"],
                state.get("sheet_name"),
            ),
        )
        output_ref = updates.pop("output_ref")
        if result.success and result.data is not None:
            if result.data.sha256 != state["file_sha256"]:
                return invariant_failure(updates, "Uploaded file hash changed during parsing")
            updates.update(
                stage="PARSED",
                parsed_ref=output_ref,
                sheet_name=result.data.sheet_name,
            )
        return updates

    def validate_node(state: AgentState) -> dict[str, Any]:
        parsed_result = ToolResult[ParsedDataset].model_validate(
            artifacts.read_json(state["parsed_ref"])
        )
        if parsed_result.data is None:
            return invariant_state("Parsed artifact has no dataset")
        result, updates = execute_tool(
            state,
            tool_name="validate_schema",
            input_ref=state["parsed_ref"],
            operation=lambda: tools.validate_schema(parsed_result.data),
        )
        updates.pop("output_ref")
        if result.success and result.data is not None:
            updates["stage"] = "VALIDATED"
            if not result.data.valid:
                updates.update(
                    status="WAITING_FOR_HUMAN",
                    wait_reason="DATA_CORRECTION_REQUIRED",
                )
        return updates

    def clean_node(state: AgentState) -> dict[str, Any]:
        parsed_result = ToolResult[ParsedDataset].model_validate(
            artifacts.read_json(state["parsed_ref"])
        )
        if parsed_result.data is None:
            return invariant_state("Parsed artifact has no dataset")
        result, updates = execute_tool(
            state,
            tool_name="clean_data",
            input_ref=state["parsed_ref"],
            operation=lambda: tools.clean_data(parsed_result.data),
        )
        output_ref = updates.pop("output_ref")
        if result.success and result.data is not None:
            updates["cleaned_ref"] = output_ref
        return updates

    def anomaly_node(state: AgentState) -> dict[str, Any]:
        cleaned_result = ToolResult[CleanedDataset].model_validate(
            artifacts.read_json(state["cleaned_ref"])
        )
        if cleaned_result.data is None:
            return invariant_state("Cleaned artifact has no dataset")
        result, updates = execute_tool(
            state,
            tool_name="detect_rule_anomalies",
            input_ref=state["cleaned_ref"],
            operation=lambda: tools.detect_rule_anomalies(
                cleaned_result.data,
                organization_id=state.get("organization_id"),
            ),
        )
        output_ref = updates.pop("output_ref")
        if result.success and result.data is not None:
            updates.update(
                stage="ANALYZED",
                anomaly_ref=output_ref,
                risk_level=result.data.risk_level,
                audit_passed=result.data.audit_passed,
                manual_review_required=result.data.manual_review_required,
            )
        return updates

    def history_node(state: AgentState) -> dict[str, Any]:
        result, updates = execute_tool(
            state,
            tool_name="query_history",
            input_ref=state["anomaly_ref"],
            operation=lambda: tools.query_history(
                organization_id=state.get("organization_id"),
                audit_task_id=state.get("audit_task_id"),
            ),
        )
        output_ref = updates.pop("output_ref")
        if result.success and result.data is not None:
            updates["history_ref"] = output_ref
        return updates

    def policy_node(state: AgentState) -> dict[str, Any]:
        anomaly_result = ToolResult[RuleDetectionData].model_validate(
            artifacts.read_json(state["anomaly_ref"])
        )
        result, updates = execute_tool(
            state,
            tool_name="retrieve_policy",
            input_ref=state["anomaly_ref"],
            operation=lambda: tools.retrieve_policy(
                [issue.code for issue in anomaly_result.issues],
                organization_id=state.get("organization_id"),
            ),
        )
        output_ref = updates.pop("output_ref")
        if result.success and result.data is not None:
            updates.update(stage="POLICY_CHECKED", policy_ref=output_ref)
        return updates

    def explanation_node(state: AgentState) -> dict[str, Any]:
        anomaly_result = ToolResult[RuleDetectionData].model_validate(
            artifacts.read_json(state["anomaly_ref"])
        )
        history = _artifact_data(
            artifacts,
            state.get("history_ref"),
            HistoryQueryData,
        )
        policy = _artifact_data(
            artifacts,
            state.get("policy_ref"),
            PolicyRetrievalData,
        )
        result, updates = execute_tool(
            state,
            tool_name="generate_explanation",
            input_ref=state["anomaly_ref"],
            operation=lambda: tools.generate_explanation(
                anomaly_result,
                history=history,
                policy=policy,
            ),
        )
        output_ref = updates.pop("output_ref")
        if result.success and result.data is not None:
            updates.update(
                stage="POLICY_CHECKED",
                explanation_ref=output_ref,
            )
            if state.get("manual_review_required"):
                updates.update(
                    status="WAITING_FOR_HUMAN",
                    wait_reason="COMPLIANCE_REVIEW_REQUIRED",
                )
        return updates

    def report_node(state: AgentState) -> dict[str, Any]:
        cleaned_result = ToolResult[CleanedDataset].model_validate(
            artifacts.read_json(state["cleaned_ref"])
        )
        anomaly_result = ToolResult[RuleDetectionData].model_validate(
            artifacts.read_json(state["anomaly_ref"])
        )
        explanation_result = ToolResult[ExplanationData].model_validate(
            artifacts.read_json(state["explanation_ref"])
        )
        if cleaned_result.data is None or explanation_result.data is None:
            return invariant_state("Report inputs are incomplete")
        history = _artifact_data(
            artifacts,
            state.get("history_ref"),
            HistoryQueryData,
        )
        policy = _artifact_data(
            artifacts,
            state.get("policy_ref"),
            PolicyRetrievalData,
        )
        result, updates = execute_tool(
            state,
            tool_name="generate_report",
            input_ref=state["explanation_ref"],
            operation=lambda: tools.generate_report(
                cleaned_result.data,
                anomaly_result,
                explanation_result.data,
                history=history,
                policy=policy,
                human_review=state.get("human_review"),
            ),
        )
        output_ref = updates.pop("output_ref")
        if result.success and result.data is not None:
            updates.update(stage="REPORT_GENERATED", report_ref=output_ref)
        return updates

    def await_data_correction(state: AgentState) -> dict[str, Any]:
        decision = interrupt(
            {
                "reason": "DATA_CORRECTION_REQUIRED",
                "validation_ref": state.get("artifacts", {}).get("validate_schema"),
                "allowed_actions": ["REPLACE_FILE", "REJECT"],
            }
        )
        if decision.get("action") == "REPLACE_FILE":
            return {
                "status": "RUNNING",
                "stage": "UPLOADED",
                "file_name": decision["file_name"],
                "file_sha256": decision["file_sha256"],
                "file_ref": decision["file_ref"],
                "sheet_name": decision.get("sheet_name"),
                "wait_reason": None,
                "last_error": None,
                "human_action": "REPLACE_FILE",
                "human_review": _human_review(decision),
                "retry_counts": {},
            }
        return {
            "status": "CANCELLED",
            "wait_reason": None,
            "human_action": "REJECT",
            "human_review": _human_review(decision),
        }

    def await_compliance_review(state: AgentState) -> dict[str, Any]:
        decision = interrupt(
            {
                "reason": "COMPLIANCE_REVIEW_REQUIRED",
                "risk_level": state.get("risk_level"),
                "audit_passed": state.get("audit_passed"),
                "anomaly_ref": state.get("anomaly_ref"),
                "history_ref": state.get("history_ref"),
                "policy_ref": state.get("policy_ref"),
                "explanation_ref": state.get("explanation_ref"),
                "allowed_actions": ["COMPLETE_REVIEW", "APPROVE", "REJECT"],
            }
        )
        action = decision.get("action")
        return {
            "status": "RUNNING" if action in {"APPROVE", "COMPLETE_REVIEW"} else "CANCELLED",
            "wait_reason": None,
            "human_action": action,
            "human_review": _human_review(decision),
        }

    def finalize_node(_: AgentState) -> dict[str, Any]:
        return {"status": "COMPLETED", "wait_reason": None, "last_error": None}

    def fail_node(state: AgentState) -> dict[str, Any]:
        return {
            "status": "FAILED",
            "wait_reason": None,
            "last_error": state.get("last_error")
            or {
                "code": "WORKFLOW_FAILED",
                "message": "Workflow stopped without a structured tool error",
                "retryable": False,
            },
        }

    def execute_tool(
        state: AgentState,
        *,
        tool_name: str,
        input_ref: str,
        operation: ToolOperation,
    ) -> tuple[ToolResult[Any], dict[str, Any]]:
        attempts = dict(state.get("attempts", {}))
        retry_counts = dict(state.get("retry_counts", {}))
        attempt = attempts.get(tool_name, 0) + 1
        attempts[tool_name] = attempt
        started_at = datetime.now(UTC)
        timer = perf_counter()
        try:
            result = operation()
        except Exception as exception:  # noqa: BLE001 - tool boundary converts failures
            retryable = isinstance(exception, (ConnectionError, TimeoutError, OSError))
            result = ToolResult(
                tool_name=tool_name,
                success=False,
                metrics=ToolMetrics(duration_ms=round((perf_counter() - timer) * 1000, 3)),
                error=ToolError(
                    code="TRANSIENT_TOOL_ERROR" if retryable else "UNEXPECTED_TOOL_ERROR",
                    message=str(exception) or exception.__class__.__name__,
                    retryable=retryable,
                ),
            )
        output_ref = artifacts.write_json(
            state["run_id"],
            f"{attempt:03d}-{tool_name}",
            result.model_dump(mode="json"),
        )
        finished_at = datetime.now(UTC)
        error = result.error.model_dump(mode="json") if result.error else None
        repository.add_tool_call(
            run_id=state["run_id"],
            tool_name=tool_name,
            attempt=attempt,
            status="SUCCEEDED" if result.success else "FAILED",
            duration_ms=result.metrics.duration_ms,
            input_ref=input_ref,
            output_ref=output_ref,
            error=error,
            started_at=started_at.isoformat(),
            finished_at=finished_at.isoformat(),
        )
        if result.success:
            retry_counts[tool_name] = 0
        elif result.error and result.error.retryable:
            retry_counts[tool_name] = retry_counts.get(tool_name, 0) + 1
        artifact_refs = dict(state.get("artifacts", {}))
        artifact_refs[tool_name] = output_ref
        return result, {
            "attempts": attempts,
            "retry_counts": retry_counts,
            "artifacts": artifact_refs,
            "output_ref": output_ref,
            "last_tool_success": result.success,
            "last_error": error,
        }

    def after_tool(state: AgentState, tool_name: str, success_node: str) -> str:
        if state.get("last_tool_success"):
            return success_node
        error = state.get("last_error") or {}
        retry_count = state.get("retry_counts", {}).get(tool_name, 0)
        if error.get("retryable") and retry_count <= max_retries:
            return tool_name
        return "fail"

    graph.add_node("parse_excel", parse_node)
    graph.add_node("validate_schema", validate_node)
    graph.add_node("clean_data", clean_node)
    graph.add_node("detect_rule_anomalies", anomaly_node)
    graph.add_node("query_history", history_node)
    graph.add_node("retrieve_policy", policy_node)
    graph.add_node("generate_explanation", explanation_node)
    graph.add_node("generate_report", report_node)
    graph.add_node("await_data_correction", await_data_correction)
    graph.add_node("await_compliance_review", await_compliance_review)
    graph.add_node("finalize", finalize_node)
    graph.add_node("fail", fail_node)

    graph.add_edge(START, "parse_excel")
    graph.add_conditional_edges(
        "parse_excel",
        lambda state: after_tool(state, "parse_excel", "validate_schema"),
    )
    graph.add_conditional_edges(
        "validate_schema",
        lambda state: _after_validation(state, max_retries),
    )
    graph.add_conditional_edges(
        "clean_data",
        lambda state: after_tool(state, "clean_data", "detect_rule_anomalies"),
    )
    graph.add_conditional_edges(
        "detect_rule_anomalies",
        lambda state: _after_anomaly(state, max_retries),
    )
    graph.add_conditional_edges(
        "query_history",
        lambda state: after_tool(state, "query_history", "retrieve_policy"),
    )
    graph.add_conditional_edges(
        "retrieve_policy",
        lambda state: after_tool(state, "retrieve_policy", "generate_explanation"),
    )
    graph.add_conditional_edges(
        "generate_explanation",
        lambda state: _after_explanation(state, max_retries),
    )
    graph.add_conditional_edges(
        "generate_report",
        lambda state: after_tool(state, "generate_report", "finalize"),
    )
    graph.add_conditional_edges(
        "await_data_correction",
        lambda state: "parse_excel" if state.get("human_action") == "REPLACE_FILE" else END,
    )
    graph.add_conditional_edges(
        "await_compliance_review",
        lambda state: (
            "generate_report"
            if state.get("human_action") in {"APPROVE", "COMPLETE_REVIEW"}
            else END
        ),
    )
    graph.add_edge("finalize", END)
    graph.add_edge("fail", END)
    return graph.compile(checkpointer=checkpointer)


def _after_validation(state: AgentState, max_retries: int) -> str:
    if state.get("last_tool_success"):
        if state.get("wait_reason") == "DATA_CORRECTION_REQUIRED":
            return "await_data_correction"
        return "clean_data"
    return _retry_or_fail(state, "validate_schema", max_retries)


def _after_anomaly(state: AgentState, max_retries: int) -> str:
    if state.get("last_tool_success"):
        if not state.get("manual_review_required"):
            return "generate_explanation"
        return "query_history"
    return _retry_or_fail(state, "detect_rule_anomalies", max_retries)


def _after_explanation(state: AgentState, max_retries: int) -> str:
    if state.get("last_tool_success"):
        if state.get("manual_review_required"):
            return "await_compliance_review"
        return "generate_report"
    return _retry_or_fail(state, "generate_explanation", max_retries)


def _retry_or_fail(state: AgentState, tool_name: str, max_retries: int) -> str:
    error = state.get("last_error") or {}
    retry_count = state.get("retry_counts", {}).get(tool_name, 0)
    if error.get("retryable") and retry_count <= max_retries:
        return tool_name
    return "fail"


def invariant_state(message: str) -> dict[str, Any]:
    return {
        "last_tool_success": False,
        "last_error": {
            "code": "WORKFLOW_STATE_INVALID",
            "message": message,
            "retryable": False,
        },
    }


def invariant_failure(updates: dict[str, Any], message: str) -> dict[str, Any]:
    updates.update(invariant_state(message))
    return updates


def _human_review(decision: dict[str, Any]) -> dict[str, Any]:
    return {
        "action": decision.get("action"),
        "reviewer": decision.get("reviewer"),
        "comment": decision.get("comment"),
        "finding_decisions": decision.get("finding_decisions", []),
        "reviewed_at": datetime.now(UTC).isoformat(),
    }


def _artifact_data(
    artifacts: ArtifactStore,
    reference: str | None,
    model: Any,
) -> Any:
    if not reference:
        return None
    result = ToolResult[model].model_validate(artifacts.read_json(reference))
    return result.data
