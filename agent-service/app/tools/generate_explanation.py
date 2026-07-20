from __future__ import annotations

from time import perf_counter

from app.llm.provider import NarrativeProvider
from app.schemas.tooling import (
    ExplanationData,
    HistoryQueryData,
    PolicyRetrievalData,
    RuleDetectionData,
    ToolIssue,
    ToolMetrics,
    ToolResult,
)
from app.tools.common import elapsed_ms

TOOL_NAME = "generate_explanation"
MAX_DETAILED_FINDINGS = 200


def generate_explanation(
    anomaly: ToolResult[RuleDetectionData],
    *,
    history: HistoryQueryData | None,
    policy: PolicyRetrievalData | None,
    provider: NarrativeProvider,
) -> ToolResult[ExplanationData]:
    started_at = perf_counter()
    context = {
        "risk_level": anomaly.data.risk_level if anomaly.data else None,
        "issues": [
            issue.model_dump(mode="json")
            for issue in anomaly.issues[:MAX_DETAILED_FINDINGS]
        ],
        "history": history.model_dump(mode="json") if history else None,
        "citations": [
            item.model_dump(mode="json") for item in (policy.citations if policy else [])
        ],
    }
    explanation = provider.explain(context)
    allowed_codes = {issue.code for issue in anomaly.issues}
    issues: list[ToolIssue] = []
    if len(anomaly.issues) > MAX_DETAILED_FINDINGS:
        issues.append(
            ToolIssue(
                code="EXPLANATION_FINDINGS_TRUNCATED",
                severity="INFO",
                message=(
                    f"异常总数为 {len(anomaly.issues)}，解释明细仅保留前 "
                    f"{MAX_DETAILED_FINDINGS} 条"
                ),
            )
        )
    if any(item.anomaly_code not in allowed_codes for item in explanation.findings):
        issues.append(
            ToolIssue(
                code="UNSUPPORTED_EXPLANATION_FINDING",
                severity="WARNING",
                message="生成器返回了输入异常之外的结论，已保留轨迹供评测",
            )
        )
    return ToolResult(
        tool_name=TOOL_NAME,
        success=True,
        data=explanation,
        issues=issues,
        metrics=ToolMetrics(
            duration_ms=elapsed_ms(started_at),
            input_rows=len(anomaly.issues),
            output_rows=len(explanation.findings),
        ),
    )
