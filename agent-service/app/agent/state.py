from __future__ import annotations

from typing import Any, TypedDict


class AgentState(TypedDict, total=False):
    """Checkpointed state contains references and decisions, never Excel bytes."""

    run_id: str
    thread_id: str
    status: str
    stage: str
    file_name: str
    file_sha256: str
    file_ref: str
    sheet_name: str | None
    audit_task_id: int | None
    organization_id: int | None
    parsed_ref: str
    cleaned_ref: str
    anomaly_ref: str
    history_ref: str
    policy_ref: str
    explanation_ref: str
    report_ref: str
    risk_level: str
    audit_passed: bool
    manual_review_required: bool
    wait_reason: str | None
    attempts: dict[str, int]
    retry_counts: dict[str, int]
    artifacts: dict[str, str]
    last_tool_success: bool
    last_error: dict[str, Any] | None
    human_action: str | None
    human_review: dict[str, Any] | None
