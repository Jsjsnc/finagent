from __future__ import annotations

from collections import Counter
from dataclasses import dataclass
from hashlib import sha256

from app.agent.tools import AgentToolExecutor
from app.evaluation.dataset import EvaluationCase, EvaluationInput
from app.evaluation.models import ParameterObservation
from app.schemas.tooling import (
    CleanedDataset,
    ExplanationData,
    GeneratedReportData,
    HistoryQueryData,
    ParsedDataset,
    PolicyRetrievalData,
    RuleDetectionData,
    ToolResult,
    ValidationData,
)


@dataclass(frozen=True)
class PreparedEvaluationInput:
    source: EvaluationInput
    content: bytes

    @property
    def sha256(self) -> str:
        return sha256(self.content).hexdigest()


class EvaluationToolExecutor(AgentToolExecutor):
    """Real tool executor with deterministic fault injection and parameter checks."""

    def __init__(
        self,
        *,
        case: EvaluationCase,
        prepared_inputs: dict[str, PreparedEvaluationInput],
        expected_organization_id: int,
        expected_audit_task_id: int,
        **kwargs,
    ) -> None:
        super().__init__(**kwargs)
        self.case = case
        self.prepared_inputs = prepared_inputs
        self.expected_organization_id = expected_organization_id
        self.expected_audit_task_id = expected_audit_task_id
        self.parameter_observations: list[ParameterObservation] = []
        self._attempts: Counter[str] = Counter()
        self._fault_failures = 0
        self._latest_anomaly: ToolResult[RuleDetectionData] | None = None

    def parse_excel(
        self,
        content: bytes,
        file_name: str,
        sheet_name: str | None,
    ) -> ToolResult[ParsedDataset]:
        expected = self.prepared_inputs.get(file_name)
        self._record(
            "parse_excel",
            {
                "known_file_name": expected is not None,
                "content_sha256": (
                    expected is not None
                    and sha256(content).hexdigest() == expected.sha256
                ),
                "sheet_name": expected is not None and sheet_name == expected.source.sheet_name,
            },
        )
        self._maybe_inject_fault("parse_excel")
        return super().parse_excel(content, file_name, sheet_name)

    def validate_schema(self, dataset: ParsedDataset) -> ToolResult[ValidationData]:
        expected = self.prepared_inputs.get(dataset.file_name)
        self._record(
            "validate_schema",
            {
                "known_parsed_file": expected is not None,
                "parsed_sha256": expected is not None and dataset.sha256 == expected.sha256,
                "parsed_sheet_name": (
                    expected is not None and dataset.sheet_name == expected.source.sheet_name
                ),
                "declared_columns_present": (
                    expected is not None
                    and set(dataset.columns)
                    == set(expected.source.rows[0].provided_columns)
                ),
            },
        )
        return super().validate_schema(dataset)

    def clean_data(self, dataset: ParsedDataset) -> ToolResult[CleanedDataset]:
        expected = self.prepared_inputs.get(dataset.file_name)
        self._record(
            "clean_data",
            {
                "known_parsed_file": expected is not None,
                "parsed_sha256": expected is not None and dataset.sha256 == expected.sha256,
                "non_empty_rows": bool(dataset.rows),
            },
        )
        return super().clean_data(dataset)

    def detect_rule_anomalies(
        self,
        dataset: CleanedDataset,
        organization_id: int | None = None,
    ) -> ToolResult[RuleDetectionData]:
        expected = self.prepared_inputs.get(dataset.file_name)
        self._record(
            "detect_rule_anomalies",
            {
                "known_cleaned_file": expected is not None,
                "cleaned_sha256": expected is not None and dataset.sha256 == expected.sha256,
                "non_empty_rows": bool(dataset.rows),
            },
        )
        result = super().detect_rule_anomalies(dataset, organization_id)
        self._latest_anomaly = result
        return result

    def query_history(
        self,
        *,
        organization_id: int | None,
        audit_task_id: int | None,
    ) -> ToolResult[HistoryQueryData]:
        self._record(
            "query_history",
            {
                "organization_id": organization_id == self.expected_organization_id,
                "audit_task_id": audit_task_id == self.expected_audit_task_id,
            },
        )
        self._maybe_inject_fault("query_history")
        return super().query_history(
            organization_id=organization_id,
            audit_task_id=audit_task_id,
        )

    def retrieve_policy(
        self,
        anomaly_codes: list[str],
        organization_id: int | None = None,
    ) -> ToolResult[PolicyRetrievalData]:
        expected_codes = (
            Counter(issue.code for issue in self._latest_anomaly.issues)
            if self._latest_anomaly
            else Counter()
        )
        self._record(
            "retrieve_policy",
            {
                "anomaly_result_available": self._latest_anomaly is not None,
                "anomaly_codes": Counter(anomaly_codes) == expected_codes,
            },
        )
        return super().retrieve_policy(anomaly_codes, organization_id)

    def generate_explanation(
        self,
        anomaly: ToolResult[RuleDetectionData],
        *,
        history: HistoryQueryData | None,
        policy: PolicyRetrievalData | None,
    ) -> ToolResult[ExplanationData]:
        risk_level = anomaly.data.risk_level if anomaly.data else None
        supporting_context_expected = risk_level in {"MEDIUM", "HIGH"}
        self._record(
            "generate_explanation",
            {
                "anomaly_result": self._matches_latest_anomaly(anomaly),
                "history_context": (history is not None) == supporting_context_expected,
                "policy_context": (policy is not None) == supporting_context_expected,
            },
        )
        return super().generate_explanation(
            anomaly,
            history=history,
            policy=policy,
        )

    def generate_report(
        self,
        cleaned: CleanedDataset,
        anomaly: ToolResult[RuleDetectionData],
        explanation: ExplanationData,
        *,
        history: HistoryQueryData | None,
        policy: PolicyRetrievalData | None,
        human_review: dict | None,
    ) -> ToolResult[GeneratedReportData]:
        expected = self.prepared_inputs.get(cleaned.file_name)
        expected_action = self.case.human_step.action if self.case.human_step else None
        actual_action = human_review.get("action") if human_review else None
        risk_level = anomaly.data.risk_level if anomaly.data else None
        supporting_context_expected = risk_level in {"MEDIUM", "HIGH"}
        self._record(
            "generate_report",
            {
                "known_cleaned_file": expected is not None,
                "cleaned_sha256": expected is not None and cleaned.sha256 == expected.sha256,
                "anomaly_result": self._matches_latest_anomaly(anomaly),
                "explanation_provider": explanation.provider == self.narrative_provider.name,
                "history_context": (history is not None) == supporting_context_expected,
                "policy_context": (policy is not None) == supporting_context_expected,
                "human_action": actual_action == expected_action,
            },
        )
        return super().generate_report(
            cleaned,
            anomaly,
            explanation,
            history=history,
            policy=policy,
            human_review=human_review,
        )

    def _record(self, tool_name: str, checks: dict[str, bool]) -> None:
        self._attempts[tool_name] += 1
        self.parameter_observations.append(
            ParameterObservation(
                sequence=len(self.parameter_observations) + 1,
                tool_name=tool_name,
                attempt=self._attempts[tool_name],
                correct=all(checks.values()),
                checks=checks,
            )
        )

    def _maybe_inject_fault(self, tool_name: str) -> None:
        fault = self.case.fault_injection
        if (
            fault is None
            or fault.tool_name != tool_name
            or self._fault_failures >= fault.failures_before_success
        ):
            return
        self._fault_failures += 1
        message = (
            f"evaluation injected {fault.exception} "
            f"{self._fault_failures}/{fault.failures_before_success}"
        )
        if fault.exception == "TimeoutError":
            raise TimeoutError(message)
        raise ConnectionError(message)

    def _matches_latest_anomaly(self, anomaly: ToolResult[RuleDetectionData]) -> bool:
        if self._latest_anomaly is None:
            return False
        return anomaly.model_dump(mode="json") == self._latest_anomaly.model_dump(mode="json")
