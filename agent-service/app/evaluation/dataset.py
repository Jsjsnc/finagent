from __future__ import annotations

import json
from datetime import date
from pathlib import Path
from typing import Literal

from pydantic import BaseModel, ConfigDict, Field, model_validator

Scenario = Literal[
    "normal_file",
    "missing_fields",
    "format_errors",
    "duplicate_data",
    "abnormal_amount",
    "policy_conflict",
    "tool_timeout",
    "database_query_failure",
    "high_risk_human_review",
]
ToolName = Literal[
    "parse_excel",
    "validate_schema",
    "clean_data",
    "detect_rule_anomalies",
    "query_history",
    "retrieve_policy",
    "generate_explanation",
    "generate_report",
]
FinalStatus = Literal["WAITING_FOR_HUMAN", "COMPLETED", "FAILED", "CANCELLED"]
WorkflowStage = Literal[
    "UPLOADED",
    "PARSED",
    "VALIDATED",
    "ANALYZED",
    "POLICY_CHECKED",
    "REPORT_GENERATED",
]
RiskLevel = Literal["LOW", "MEDIUM", "HIGH"]
WaitReason = Literal[
    "DATA_CORRECTION_REQUIRED",
    "HIGH_RISK_REVIEW",
    "COMPLIANCE_REVIEW_REQUIRED",
]
HumanAction = Literal["APPROVE", "REJECT", "REPLACE_FILE", "COMPLETE_REVIEW"]

REQUIRED_SCENARIOS: tuple[Scenario, ...] = (
    "normal_file",
    "missing_fields",
    "format_errors",
    "duplicate_data",
    "abnormal_amount",
    "policy_conflict",
    "tool_timeout",
    "database_query_failure",
    "high_risk_human_review",
)
CANONICAL_COLUMNS = (
    "expense_id",
    "employee_id",
    "department",
    "expense_date",
    "submission_date",
    "expense_type",
    "amount",
    "invoice_number",
    "merchant",
    "currency",
    "description",
)
ALLOWED_TOOL_NAMES = frozenset(ToolName.__args__)


class StrictModel(BaseModel):
    model_config = ConfigDict(extra="forbid")


class DatasetPolicy(StrictModel):
    high_amount_threshold: float = Field(gt=0)
    default_currency: str = Field(min_length=3, max_length=3)
    max_retries: int = Field(ge=0, le=10)


class ExpenseInputRow(StrictModel):
    expense_id: str | None = None
    employee_id: str | None = None
    department: str | None = None
    expense_date: str | None = None
    submission_date: str | None = None
    expense_type: str | None = None
    amount: float | str | None = None
    invoice_number: str | None = None
    merchant: str | None = None
    currency: str | None = None
    description: str | None = None

    @property
    def provided_columns(self) -> set[str]:
        return set(self.model_fields_set)


class EvaluationInput(StrictModel):
    file_name: str = Field(pattern=r"^[a-z0-9][a-z0-9_-]*\.xlsx$")
    sheet_name: str = Field(min_length=1, max_length=31)
    omit_columns: list[str] = Field(default_factory=list)
    rows: list[ExpenseInputRow] = Field(min_length=1)

    @model_validator(mode="after")
    def validate_omissions(self) -> EvaluationInput:
        if len(self.omit_columns) != len(set(self.omit_columns)):
            raise ValueError("omit_columns must be unique")
        unknown = set(self.omit_columns) - set(CANONICAL_COLUMNS)
        if unknown:
            raise ValueError(f"omit_columns contains unknown columns: {sorted(unknown)}")
        expected_columns = set(CANONICAL_COLUMNS) - set(self.omit_columns)
        for index, row in enumerate(self.rows, start=1):
            if row.provided_columns != expected_columns:
                missing = sorted(expected_columns - row.provided_columns)
                unexpected = sorted(row.provided_columns - expected_columns)
                raise ValueError(
                    f"row {index} does not match declared columns; "
                    f"missing={missing}, unexpected={unexpected}"
                )
        return self


class FaultInjection(StrictModel):
    tool_name: ToolName
    exception: Literal["TimeoutError", "ConnectionError"]
    failures_before_success: int = Field(ge=1, le=20)


class HumanStep(StrictModel):
    reason: WaitReason
    action: HumanAction | None = None
    comment: str | None = Field(default=None, max_length=500)
    replacement_input: EvaluationInput | None = None

    @model_validator(mode="after")
    def validate_action(self) -> HumanStep:
        if self.reason == "DATA_CORRECTION_REQUIRED":
            if self.action not in {None, "REPLACE_FILE"}:
                raise ValueError("data correction only supports REPLACE_FILE")
            if (self.action == "REPLACE_FILE") != (self.replacement_input is not None):
                raise ValueError("REPLACE_FILE requires replacement_input and vice versa")
        else:
            if self.action not in {"APPROVE", "REJECT", "COMPLETE_REVIEW"}:
                raise ValueError(
                    "compliance review requires COMPLETE_REVIEW, APPROVE or REJECT"
                )
            if self.replacement_input is not None:
                raise ValueError("high-risk review cannot replace the input file")
        if self.action is not None and not self.comment:
            raise ValueError("a completed human action requires a comment")
        return self


class ExpectedIssue(StrictModel):
    code: str = Field(pattern=r"^[A-Z][A-Z0-9_]*$")
    count: int = Field(gt=0)


class ExpectedOutcome(StrictModel):
    final_status: FinalStatus
    stage: WorkflowStage
    risk_level: RiskLevel | None
    audit_passed: bool | None
    wait_reason: WaitReason | None
    tool_path: str = Field(pattern=r"^[a-z][a-z0-9_]*$")
    issues: list[ExpectedIssue] = Field(default_factory=list)
    error_code: str | None = Field(default=None, pattern=r"^[A-Z][A-Z0-9_]*$")
    report_expected: bool

    @model_validator(mode="after")
    def validate_terminal_state(self) -> ExpectedOutcome:
        issue_codes = [issue.code for issue in self.issues]
        if len(issue_codes) != len(set(issue_codes)):
            raise ValueError("expected issue codes must be unique")
        if self.final_status == "WAITING_FOR_HUMAN":
            if self.wait_reason is None:
                raise ValueError("WAITING_FOR_HUMAN requires wait_reason")
        elif self.wait_reason is not None:
            raise ValueError("terminal outcomes cannot keep wait_reason")
        if self.final_status == "FAILED":
            if self.error_code is None:
                raise ValueError("FAILED requires error_code")
        elif self.error_code is not None:
            raise ValueError("only FAILED outcomes may define error_code")
        if self.report_expected != (
            self.final_status == "COMPLETED" and self.stage == "REPORT_GENERATED"
        ):
            raise ValueError("report_expected must match a completed report stage")
        return self


class EvaluationCase(StrictModel):
    case_id: str = Field(pattern=r"^[A-Z]+-[0-9]{3}$")
    scenario: Scenario
    title: str = Field(min_length=1, max_length=100)
    input: EvaluationInput
    fault_injection: FaultInjection | None = None
    human_step: HumanStep | None = None
    expected: ExpectedOutcome


class EvaluationDataset(StrictModel):
    dataset_id: str = Field(pattern=r"^[a-z0-9][a-z0-9-]*$")
    version: str = Field(pattern=r"^[0-9]+\.[0-9]+\.[0-9]+$")
    seed: int = Field(gt=0)
    generated_on: date
    synthetic: bool
    description: str = Field(min_length=1, max_length=500)
    policy: DatasetPolicy
    required_scenarios: list[Scenario]
    default_columns: list[str]
    column_headers: dict[str, str]
    tool_paths: dict[str, list[ToolName]]
    cases: list[EvaluationCase] = Field(min_length=1)

    def resolve_tool_path(self, case: EvaluationCase) -> tuple[ToolName, ...]:
        return tuple(self.tool_paths[case.expected.tool_path])

    @model_validator(mode="after")
    def validate_dataset_contract(self) -> EvaluationDataset:
        if not self.synthetic:
            raise ValueError("evaluation datasets must be explicitly synthetic")
        if self.required_scenarios != list(REQUIRED_SCENARIOS):
            raise ValueError("required_scenarios must use the canonical ordered scenario list")
        if self.default_columns != list(CANONICAL_COLUMNS):
            raise ValueError("default_columns must use the canonical ordered column list")
        if set(self.column_headers) != set(CANONICAL_COLUMNS):
            raise ValueError("column_headers must cover every canonical column exactly once")
        if len(set(self.column_headers.values())) != len(self.column_headers):
            raise ValueError("column header labels must be unique")

        scenario_set = {case.scenario for case in self.cases}
        if scenario_set != set(REQUIRED_SCENARIOS):
            missing = sorted(set(REQUIRED_SCENARIOS) - scenario_set)
            extra = sorted(scenario_set - set(REQUIRED_SCENARIOS))
            raise ValueError(f"scenario coverage mismatch; missing={missing}, extra={extra}")

        case_ids = [case.case_id for case in self.cases]
        if len(case_ids) != len(set(case_ids)):
            raise ValueError("case_id values must be unique")

        all_file_names: list[str] = []
        for case in self.cases:
            all_file_names.append(case.input.file_name)
            if case.human_step and case.human_step.replacement_input:
                all_file_names.append(case.human_step.replacement_input.file_name)
        if len(all_file_names) != len(set(all_file_names)):
            raise ValueError("input and replacement file names must be globally unique")

        if not self.tool_paths:
            raise ValueError("tool_paths cannot be empty")
        for alias, path in self.tool_paths.items():
            if not alias or not path:
                raise ValueError("tool path aliases and paths cannot be empty")

        for case in self.cases:
            self._validate_case(case)
        return self

    def _validate_case(self, case: EvaluationCase) -> None:
        if case.expected.tool_path not in self.tool_paths:
            raise ValueError(f"{case.case_id} references an unknown tool path")
        path = self.resolve_tool_path(case)

        for source in self._case_inputs(case):
            for row in source.rows:
                for field in ("expense_id", "employee_id", "invoice_number"):
                    value = getattr(row, field)
                    allowed_invoice_markers = {"无", "无发票", "N/A", "NA", "NONE"}
                    if (
                        value is not None
                        and not value.startswith("EV-")
                        and not (
                            field == "invoice_number"
                            and value.upper() in allowed_invoice_markers
                        )
                    ):
                        raise ValueError(f"{case.case_id} contains a non-synthetic {field}")
                if row.merchant is not None and not row.merchant.startswith("合成"):
                    raise ValueError(f"{case.case_id} contains a non-synthetic merchant")

        human = case.human_step
        expected = case.expected
        if expected.final_status == "WAITING_FOR_HUMAN":
            if human is None or human.action is not None or human.reason != expected.wait_reason:
                raise ValueError(f"{case.case_id} has an inconsistent pending human step")
        if expected.final_status == "CANCELLED":
            if human is None or human.action != "REJECT":
                raise ValueError(f"{case.case_id} cancellation requires a human rejection")
        if (
            human
            and human.reason == "COMPLIANCE_REVIEW_REQUIRED"
            and expected.risk_level == "LOW"
        ):
            raise ValueError(f"{case.case_id} compliance review requires an anomaly")
        if (
            human
            and human.action in {"APPROVE", "COMPLETE_REVIEW"}
            and expected.final_status != "COMPLETED"
        ):
            raise ValueError(f"{case.case_id} completed review must complete the run")
        if human and human.action == "REPLACE_FILE" and expected.final_status != "COMPLETED":
            raise ValueError(f"{case.case_id} replacement must complete the run")

        fault = case.fault_injection
        if fault is None:
            if case.scenario in {"tool_timeout", "database_query_failure"}:
                raise ValueError(f"{case.case_id} requires fault_injection")
            return
        expected_scenario = (
            "tool_timeout" if fault.exception == "TimeoutError" else "database_query_failure"
        )
        if case.scenario != expected_scenario:
            raise ValueError(f"{case.case_id} fault does not match its scenario")
        expected_attempts = min(
            fault.failures_before_success + 1,
            self.policy.max_retries + 1,
        )
        if path.count(fault.tool_name) != expected_attempts:
            raise ValueError(f"{case.case_id} tool path does not match retry policy")
        retries_exhausted = fault.failures_before_success > self.policy.max_retries
        if retries_exhausted != (expected.final_status == "FAILED"):
            raise ValueError(f"{case.case_id} final status does not match retry outcome")

    @staticmethod
    def _case_inputs(case: EvaluationCase) -> tuple[EvaluationInput, ...]:
        replacement = case.human_step.replacement_input if case.human_step else None
        return (case.input, replacement) if replacement else (case.input,)


def default_dataset_path() -> Path:
    return Path(__file__).resolve().parents[3] / "data" / "evaluation" / "dataset-v1.json"


def load_evaluation_dataset(path: Path | str | None = None) -> EvaluationDataset:
    dataset_path = Path(path) if path is not None else default_dataset_path()
    raw = json.loads(dataset_path.read_text(encoding="utf-8"))
    return EvaluationDataset.model_validate(raw)
