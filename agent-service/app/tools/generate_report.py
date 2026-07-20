from __future__ import annotations

from decimal import Decimal
from hashlib import sha256
from time import perf_counter
from typing import Any

from app.llm.provider import NarrativeProvider
from app.schemas.tooling import (
    CleanedDataset,
    ExplanationData,
    GeneratedReportData,
    HistoryQueryData,
    PolicyRetrievalData,
    ReportEvidence,
    RuleDetectionData,
    ToolMetrics,
    ToolResult,
)
from app.tools.common import elapsed_ms, parse_decimal

TOOL_NAME = "generate_report"
MAX_REPORT_EVIDENCE_PER_TYPE = 200


def generate_report(
    cleaned: CleanedDataset,
    anomaly: ToolResult[RuleDetectionData],
    explanation: ExplanationData,
    *,
    history: HistoryQueryData | None,
    policy: PolicyRetrievalData | None,
    human_review: dict[str, Any] | None,
    provider: NarrativeProvider,
) -> ToolResult[GeneratedReportData]:
    started_at = perf_counter()
    detection = anomaly.data
    if detection is None:
        raise ValueError("Anomaly result has no detection data")
    total_amount = sum(
        (parse_decimal(row.values.get("amount")) or Decimal("0"))
        for row in cleaned.rows
    )
    evidence = _evidence(anomaly, history, policy, human_review)
    context = {
        "file_name": cleaned.file_name,
        "risk_level": detection.risk_level,
        "row_count": len(cleaned.rows),
        "total_amount": float(total_amount),
        "anomaly_count": len(anomaly.issues),
        "explanation": explanation.model_dump(mode="json"),
        "finding_lines": [
            f"- [{finding.anomaly_code}] {finding.conclusion}"
            for finding in explanation.findings
        ],
        "citation_lines": [
            f"- [{item.citation_id}] {item.section_title}：{item.excerpt}"
            for item in (policy.citations if policy else [])
        ],
        "conclusion": (
            "规则审核通过。" if detection.audit_passed else "存在规则异常，请结合人工复核结论处理。"
        ),
        "human_review": human_review,
    }
    title, executive_summary, markdown = provider.compose_report(context)
    digest = sha256(markdown.encode("utf-8")).hexdigest()
    report = GeneratedReportData(
        title=title,
        executive_summary=executive_summary,
        risk_level=detection.risk_level,
        audit_passed=detection.audit_passed,
        row_count=len(cleaned.rows),
        total_amount=float(total_amount),
        anomaly_count=len(anomaly.issues),
        markdown=markdown,
        content_sha256=digest,
        evidence=evidence,
        provider=provider.name,
        model=provider.model,
    )
    return ToolResult(
        tool_name=TOOL_NAME,
        success=True,
        data=report,
        metrics=ToolMetrics(
            duration_ms=elapsed_ms(started_at),
            input_rows=len(cleaned.rows),
            output_rows=1,
        ),
    )


def _evidence(
    anomaly: ToolResult[RuleDetectionData],
    history: HistoryQueryData | None,
    policy: PolicyRetrievalData | None,
    human_review: dict[str, Any] | None,
) -> list[ReportEvidence]:
    items = [
        ReportEvidence(
            evidence_type="ANOMALY",
            source_ref=f"row:{issue.row_number}" if issue.row_number else "dataset",
            title=issue.code,
            excerpt=issue.message,
        )
        for issue in anomaly.issues[:MAX_REPORT_EVIDENCE_PER_TYPE]
    ]
    items.extend(
        ReportEvidence(
            evidence_type="POLICY",
            source_ref=citation.citation_id,
            title=citation.section_title,
            excerpt=citation.excerpt,
        )
        for citation in (policy.citations if policy else [])
    )
    items.extend(
        ReportEvidence(
            evidence_type="HISTORY",
            source_ref=f"audit-task:{record.task_id}",
            title=record.task_name,
            excerpt=(
                f"历史风险={record.risk_level or 'UNKNOWN'}，异常数={record.anomaly_count}"
            ),
        )
        for record in (
            history.records[:MAX_REPORT_EVIDENCE_PER_TYPE] if history else []
        )
    )
    if human_review:
        items.append(
            ReportEvidence(
                evidence_type="HUMAN_REVIEW",
                source_ref=str(human_review.get("reviewer", "unknown")),
                title="人工复核",
                excerpt=str(human_review.get("comment") or human_review.get("action")),
            )
        )
    return items
