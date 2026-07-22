from __future__ import annotations

from datetime import datetime
from typing import Any, Generic, Literal, TypeVar

from pydantic import BaseModel, ConfigDict, Field

DataT = TypeVar("DataT")
IssueSeverity = Literal["INFO", "WARNING", "ERROR", "BLOCKER"]


class ToolIssue(BaseModel):
    model_config = ConfigDict(extra="forbid")

    code: str
    severity: IssueSeverity
    message: str
    row_number: int | None = None
    field: str | None = None
    value: Any = None
    finding_id: str | None = None
    sheet_name: str | None = None
    cell_reference: str | None = None
    related_rows: list[int] = Field(default_factory=list)
    expected_value: Any = None


class ToolError(BaseModel):
    model_config = ConfigDict(extra="forbid")

    code: str
    message: str
    retryable: bool = False


class ToolMetrics(BaseModel):
    model_config = ConfigDict(extra="forbid")

    duration_ms: float = 0
    input_rows: int = 0
    output_rows: int = 0
    change_count: int = 0


class ToolResult(BaseModel, Generic[DataT]):
    model_config = ConfigDict(extra="forbid")

    tool_name: str
    success: bool
    data: DataT | None = None
    issues: list[ToolIssue] = Field(default_factory=list)
    metrics: ToolMetrics = Field(default_factory=ToolMetrics)
    error: ToolError | None = None


class DataRow(BaseModel):
    model_config = ConfigDict(extra="forbid")

    source_row: int = Field(ge=2)
    values: dict[str, Any]


class ParsedDataset(BaseModel):
    model_config = ConfigDict(extra="forbid")

    file_name: str
    sha256: str = Field(pattern=r"^[0-9a-f]{64}$")
    sheet_name: str
    source_columns: list[str]
    columns: list[str]
    column_mapping: dict[str, str]
    unmapped_columns: list[str] = Field(default_factory=list)
    rows: list[DataRow]


class ValidationData(BaseModel):
    model_config = ConfigDict(extra="forbid")

    valid: bool
    required_columns: list[str]
    missing_columns: list[str]
    checked_rows: int
    blocker_count: int
    error_count: int
    warning_count: int


class DataChange(BaseModel):
    model_config = ConfigDict(extra="forbid")

    row_number: int
    field: str
    before: Any = None
    after: Any = None
    reason: str


class CleanedDataset(BaseModel):
    model_config = ConfigDict(extra="forbid")

    file_name: str
    sha256: str
    sheet_name: str
    columns: list[str]
    rows: list[DataRow]
    changes: list[DataChange] = Field(default_factory=list)


class RuleDetectionData(BaseModel):
    model_config = ConfigDict(extra="forbid")

    evaluated_rows: int
    risk_level: Literal["LOW", "MEDIUM", "HIGH"]
    audit_passed: bool
    counts_by_code: dict[str, int]
    manual_review_required: bool = False


class HistoricalAuditRecord(BaseModel):
    model_config = ConfigDict(extra="forbid")

    task_id: int
    task_name: str
    risk_level: Literal["LOW", "MEDIUM", "HIGH"] | None = None
    final_state: str
    report_version: int
    total_amount: float
    anomaly_count: int
    completed_at: datetime


class HistoryQueryData(BaseModel):
    model_config = ConfigDict(extra="forbid")

    organization_id: int | None = None
    records: list[HistoricalAuditRecord] = Field(default_factory=list)
    source: Literal["JAVA_AUDIT_HISTORY", "NO_BUSINESS_CONTEXT"]


class PolicyCitation(BaseModel):
    model_config = ConfigDict(extra="forbid")

    citation_id: str
    policy_id: str
    policy_title: str
    section_id: str
    section_title: str
    excerpt: str
    score: float = Field(ge=0)


class PolicyRetrievalData(BaseModel):
    model_config = ConfigDict(extra="forbid")

    query_codes: list[str]
    citations: list[PolicyCitation] = Field(default_factory=list)


class ExplanationFinding(BaseModel):
    model_config = ConfigDict(extra="forbid")

    anomaly_code: str
    severity: IssueSeverity
    conclusion: str = Field(max_length=1000)
    row_number: int | None = None
    policy_citation_ids: list[str] = Field(default_factory=list)


class ExplanationData(BaseModel):
    model_config = ConfigDict(extra="forbid")

    summary: str = Field(max_length=2000)
    findings: list[ExplanationFinding] = Field(default_factory=list)
    provider: str
    model: str


class ReportEvidence(BaseModel):
    model_config = ConfigDict(extra="forbid")

    evidence_type: Literal["ANOMALY", "POLICY", "HISTORY", "HUMAN_REVIEW"]
    source_ref: str = Field(max_length=255)
    title: str = Field(max_length=255)
    excerpt: str = Field(max_length=2000)


class GeneratedReportData(BaseModel):
    model_config = ConfigDict(extra="forbid")

    title: str = Field(max_length=255)
    executive_summary: str = Field(max_length=2000)
    risk_level: Literal["LOW", "MEDIUM", "HIGH"]
    audit_passed: bool
    row_count: int
    total_amount: float
    anomaly_count: int
    markdown: str = Field(max_length=250_000)
    content_sha256: str = Field(pattern=r"^[0-9a-f]{64}$")
    evidence: list[ReportEvidence] = Field(default_factory=list)
    provider: str = Field(max_length=64)
    model: str = Field(max_length=128)


class AuditPreviewResponse(BaseModel):
    model_config = ConfigDict(extra="forbid")

    execution_success: bool
    audit_passed: bool | None = None
    stopped_after: str | None = None
    parse: ToolResult[ParsedDataset]
    validation: ToolResult[ValidationData] | None = None
    cleaning: ToolResult[CleanedDataset] | None = None
    anomaly_detection: ToolResult[RuleDetectionData] | None = None


class ReviewContextData(BaseModel):
    """Read-only evidence package rendered by the human review workspace."""

    model_config = ConfigDict(extra="forbid")

    file_name: str
    file_sha256: str
    parsed: ParsedDataset | None = None
    validation_issues: list[ToolIssue] = Field(default_factory=list)
    findings: list[ToolIssue] = Field(default_factory=list)
    history: HistoryQueryData | None = None
    policy: PolicyRetrievalData | None = None
    explanation: ExplanationData | None = None
