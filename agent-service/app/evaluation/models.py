from __future__ import annotations

from datetime import datetime
from typing import Any, Literal

from pydantic import BaseModel, ConfigDict, Field

from app.evaluation.dataset import FinalStatus, RiskLevel, Scenario, WaitReason, WorkflowStage


class EvaluationModel(BaseModel):
    model_config = ConfigDict(extra="forbid")


class ParameterObservation(EvaluationModel):
    sequence: int = Field(ge=1)
    tool_name: str
    attempt: int = Field(ge=1)
    correct: bool
    checks: dict[str, bool]


class RawToolCall(EvaluationModel):
    sequence: int = Field(ge=1)
    tool_name: str
    attempt: int = Field(ge=1)
    status: Literal["SUCCEEDED", "FAILED"]
    duration_ms: float = Field(ge=0)
    input_ref: str
    output_ref: str | None = None
    error_code: str | None = None
    output: dict[str, Any] | None = None


class CaseEvaluationResult(EvaluationModel):
    case_id: str
    scenario: Scenario
    run_id: str
    started_at: datetime
    finished_at: datetime
    duration_ms: float = Field(ge=0)
    tool_duration_ms: float = Field(ge=0)

    expected_status: FinalStatus
    actual_status: FinalStatus
    expected_stage: WorkflowStage
    actual_stage: WorkflowStage
    expected_risk_level: RiskLevel | None = None
    actual_risk_level: RiskLevel | None = None
    expected_audit_passed: bool | None = None
    actual_audit_passed: bool | None = None
    expected_wait_reason: WaitReason | None = None
    actual_wait_reason: WaitReason | None = None
    expected_error_code: str | None = None
    actual_error_code: str | None = None
    expected_report: bool
    actual_report: bool

    expected_tool_path: list[str]
    actual_tool_path: list[str]
    expected_issues: dict[str, int]
    actual_issues: dict[str, int]
    expected_human_reason: WaitReason | None = None
    expected_human_action: str | None = None
    initial_status: FinalStatus
    initial_wait_reason: WaitReason | None = None

    outcome_match: bool
    tool_path_match: bool
    issues_match: bool
    parameters_match: bool
    case_passed: bool
    runner_error: str | None = None

    provider: str
    model: str
    billable_model_calls: int = Field(ge=0)
    non_billable_narrative_calls: int = Field(ge=0)
    model_cost_cny: float = Field(ge=0)
    parameter_observations: list[ParameterObservation]
    tool_calls: list[RawToolCall]


class EvaluationMetrics(EvaluationModel):
    total_cases: int = Field(gt=0)
    outcome_matches: int = Field(ge=0)
    full_case_passes: int = Field(ge=0)
    end_to_end_task_success_rate: float = Field(ge=0, le=1)
    full_case_pass_rate: float = Field(ge=0, le=1)

    tool_path_matches: int = Field(ge=0)
    tool_selection_accuracy: float = Field(ge=0, le=1)
    parameter_checks: int = Field(ge=0)
    correct_parameter_checks: int = Field(ge=0)
    tool_parameter_accuracy: float = Field(ge=0, le=1)

    anomaly_true_positive: int = Field(ge=0)
    anomaly_false_positive: int = Field(ge=0)
    anomaly_false_negative: int = Field(ge=0)
    anomaly_precision: float = Field(ge=0, le=1)
    anomaly_recall: float = Field(ge=0, le=1)
    anomaly_f1: float = Field(ge=0, le=1)
    anomaly_exact_match_cases: int = Field(ge=0)
    anomaly_exact_match_rate: float = Field(ge=0, le=1)

    fault_cases: int = Field(ge=0)
    fault_outcome_matches: int = Field(ge=0)
    fault_outcome_accuracy: float = Field(ge=0, le=1)
    recoverable_fault_cases: int = Field(ge=0)
    recovered_fault_cases: int = Field(ge=0)
    failure_recovery_rate: float = Field(ge=0, le=1)

    high_risk_true_positive: int = Field(ge=0)
    high_risk_false_positive: int = Field(ge=0)
    high_risk_false_negative: int = Field(ge=0)
    high_risk_true_negative: int = Field(ge=0)
    high_risk_intervention_precision: float = Field(ge=0, le=1)
    high_risk_intervention_recall: float = Field(ge=0, le=1)
    high_risk_intervention_accuracy: float = Field(ge=0, le=1)

    average_audit_time_ms: float = Field(ge=0)
    median_audit_time_ms: float = Field(ge=0)
    p95_audit_time_ms: float = Field(ge=0)
    total_audit_time_ms: float = Field(ge=0)
    provider: str
    model: str
    billable_model_calls: int = Field(ge=0)
    non_billable_narrative_calls: int = Field(ge=0)
    model_cost_cny: float = Field(ge=0)
    cost_basis: str


class EvaluationReport(EvaluationModel):
    evaluation_id: str
    dataset_id: str
    dataset_version: str
    dataset_seed: int
    started_at: datetime
    finished_at: datetime
    provider: str
    model: str
    metrics: EvaluationMetrics
    cases: list[CaseEvaluationResult]
