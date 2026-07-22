from __future__ import annotations

from pathlib import Path

from app.integration.java_compliance_client import JavaComplianceClient
from app.llm.provider import MockNarrativeProvider, NarrativeProvider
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
from app.tools.clean_data import clean_data
from app.tools.detect_rule_anomalies import detect_rule_anomalies
from app.tools.expense_schema import ExpenseAuditPolicy, ParseLimits
from app.tools.generate_explanation import generate_explanation
from app.tools.generate_report import generate_report
from app.tools.parse_excel import parse_excel
from app.tools.query_history import HistoryQuery, query_history
from app.tools.retrieve_policy import PolicyKnowledgeBase, retrieve_policy
from app.tools.validate_schema import validate_schema


class AgentToolExecutor:
    """Injectable boundary between workflow orchestration and deterministic tools."""

    def __init__(
        self,
        *,
        limits: ParseLimits,
        policy: ExpenseAuditPolicy,
        history_query: HistoryQuery | None = None,
        policy_knowledge_base: PolicyKnowledgeBase | None = None,
        narrative_provider: NarrativeProvider | None = None,
        compliance_client: JavaComplianceClient | None = None,
    ) -> None:
        self.limits = limits
        self.policy = policy
        self.history_query = history_query or (lambda _organization, _task, _limit: [])
        self.policy_knowledge_base = policy_knowledge_base or PolicyKnowledgeBase(
            Path(__file__).resolve().parents[1] / "resources" / "policies"
        )
        self.narrative_provider = narrative_provider or MockNarrativeProvider()
        self.compliance_client = compliance_client

    def parse_excel(
        self,
        content: bytes,
        file_name: str,
        sheet_name: str | None,
    ) -> ToolResult[ParsedDataset]:
        return parse_excel(content, file_name, sheet_name=sheet_name, limits=self.limits)

    def validate_schema(self, dataset: ParsedDataset) -> ToolResult[ValidationData]:
        return validate_schema(dataset)

    def clean_data(self, dataset: ParsedDataset) -> ToolResult[CleanedDataset]:
        return clean_data(dataset, policy=self.policy)

    def detect_rule_anomalies(
        self,
        dataset: CleanedDataset,
        organization_id: int | None = None,
    ) -> ToolResult[RuleDetectionData]:
        policy = self.policy
        if self.compliance_client is not None and organization_id is not None:
            policy = self.compliance_client.policy(organization_id, self.policy)
        return detect_rule_anomalies(dataset, policy=policy)

    def query_history(
        self,
        *,
        organization_id: int | None,
        audit_task_id: int | None,
    ) -> ToolResult[HistoryQueryData]:
        return query_history(
            organization_id=organization_id,
            audit_task_id=audit_task_id,
            provider=self.history_query,
        )

    def retrieve_policy(
        self,
        anomaly_codes: list[str],
        organization_id: int | None = None,
    ) -> ToolResult[PolicyRetrievalData]:
        snapshots = None
        if self.compliance_client is not None and organization_id is not None:
            snapshots = self.compliance_client.policies(organization_id)
        return retrieve_policy(
            anomaly_codes,
            knowledge_base=self.policy_knowledge_base,
            snapshots=snapshots,
        )

    def generate_explanation(
        self,
        anomaly: ToolResult[RuleDetectionData],
        *,
        history: HistoryQueryData | None,
        policy: PolicyRetrievalData | None,
    ) -> ToolResult[ExplanationData]:
        return generate_explanation(
            anomaly,
            history=history,
            policy=policy,
            provider=self.narrative_provider,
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
        return generate_report(
            cleaned,
            anomaly,
            explanation,
            history=history,
            policy=policy,
            human_review=human_review,
            provider=self.narrative_provider,
        )
