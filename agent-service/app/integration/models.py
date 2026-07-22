from __future__ import annotations

from datetime import datetime
from typing import Literal

from pydantic import BaseModel, ConfigDict, Field, model_validator
from pydantic.alias_generators import to_camel


class IntegrationModel(BaseModel):
    model_config = ConfigDict(
        alias_generator=to_camel,
        populate_by_name=True,
        extra="forbid",
    )


class AgentExecutionRequestEvent(IntegrationModel):
    schema_version: Literal["1.0"]
    message_id: str
    event_type: Literal["AUDIT_AGENT_REQUESTED"]
    occurred_at: datetime
    correlation_id: str
    audit_task_id: int
    file_version_id: int
    organization_id: int
    requested_by: int
    original_file_name: str
    file_sha256: str


class AgentFindingDecision(IntegrationModel):
    finding_id: str
    decision: Literal["CONFIRMED", "FALSE_POSITIVE"]
    comment: str | None = None


class AgentResumeRequestEvent(IntegrationModel):
    schema_version: Literal["1.0"]
    message_id: str
    event_type: Literal["AUDIT_AGENT_RESUME_REQUESTED"]
    occurred_at: datetime
    correlation_id: str
    request_message_id: str
    audit_task_id: int
    organization_id: int
    agent_run_id: str
    action: Literal["APPROVE", "REJECT", "COMPLETE_REVIEW"]
    reviewer_id: int
    reviewer_name: str
    comment: str | None = None
    finding_decisions: list[AgentFindingDecision] = Field(default_factory=list)


class AgentExecutionError(IntegrationModel):
    code: str
    message: str
    retryable: bool = False


class AgentReportEvidence(IntegrationModel):
    evidence_type: Literal["ANOMALY", "POLICY", "HISTORY", "HUMAN_REVIEW"]
    source_ref: str
    title: str
    excerpt: str


class AgentReportPayload(IntegrationModel):
    title: str
    executive_summary: str
    risk_level: Literal["LOW", "MEDIUM", "HIGH"]
    audit_passed: bool
    row_count: int
    total_amount: float
    anomaly_count: int
    markdown: str
    content_sha256: str
    evidence: list[AgentReportEvidence]
    provider: str
    model: str


class AgentExecutionResultEvent(IntegrationModel):
    schema_version: Literal["1.0"] = "1.0"
    message_id: str
    event_type: Literal["AUDIT_AGENT_RESULT"] = "AUDIT_AGENT_RESULT"
    occurred_at: datetime
    correlation_id: str
    request_message_id: str
    command_message_id: str | None = None
    audit_task_id: int
    organization_id: int
    agent_run_id: str | None = None
    status: Literal["WAITING_FOR_HUMAN", "COMPLETED", "FAILED", "CANCELLED"]
    stage: Literal[
        "UPLOADED",
        "PARSED",
        "VALIDATED",
        "ANALYZED",
        "POLICY_CHECKED",
        "REPORT_GENERATED",
    ]
    risk_level: Literal["LOW", "MEDIUM", "HIGH"] | None = None
    audit_passed: bool | None = None
    wait_reason: str | None = None
    error: AgentExecutionError | None = None
    report: AgentReportPayload | None = None

    @model_validator(mode="after")
    def default_command_message_id(self) -> AgentExecutionResultEvent:
        if self.command_message_id is None:
            self.command_message_id = self.request_message_id
        return self
