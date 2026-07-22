from __future__ import annotations

from datetime import datetime
from typing import Literal

from pydantic import BaseModel, ConfigDict, Field

RunStatus = Literal["RUNNING", "WAITING_FOR_HUMAN", "COMPLETED", "FAILED", "CANCELLED"]
WorkflowStage = Literal[
    "UPLOADED",
    "PARSED",
    "VALIDATED",
    "ANALYZED",
    "POLICY_CHECKED",
    "REPORT_GENERATED",
]
WaitReason = Literal[
    "DATA_CORRECTION_REQUIRED",
    "HIGH_RISK_REVIEW",
    "COMPLIANCE_REVIEW_REQUIRED",
]


class AgentRunError(BaseModel):
    model_config = ConfigDict(extra="forbid")

    code: str
    message: str
    retryable: bool = False


class AgentRunResponse(BaseModel):
    model_config = ConfigDict(extra="forbid")

    run_id: str
    thread_id: str
    status: RunStatus
    stage: WorkflowStage
    file_name: str
    file_sha256: str
    sheet_name: str | None = None
    risk_level: Literal["LOW", "MEDIUM", "HIGH"] | None = None
    audit_passed: bool | None = None
    wait_reason: WaitReason | None = None
    attempts: dict[str, int] = Field(default_factory=dict)
    artifacts: dict[str, str] = Field(default_factory=dict)
    error: AgentRunError | None = None
    created_at: datetime
    updated_at: datetime
    completed_at: datetime | None = None


class ToolCallResponse(BaseModel):
    model_config = ConfigDict(extra="forbid")

    sequence: int
    tool_name: str
    attempt: int
    status: Literal["SUCCEEDED", "FAILED"]
    duration_ms: float
    input_ref: str
    output_ref: str | None = None
    error: AgentRunError | None = None
    started_at: datetime
    finished_at: datetime


class ToolCallListResponse(BaseModel):
    model_config = ConfigDict(extra="forbid")

    run_id: str
    items: list[ToolCallResponse]


class ResumeAgentRunRequest(BaseModel):
    model_config = ConfigDict(extra="forbid")

    action: Literal["APPROVE", "REJECT", "REPLACE_FILE", "COMPLETE_REVIEW"]
    reviewer: str = Field(min_length=1, max_length=100)
    comment: str | None = Field(default=None, max_length=500)
