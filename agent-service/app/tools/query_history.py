from __future__ import annotations

from collections.abc import Callable
from time import perf_counter

from app.schemas.tooling import (
    HistoricalAuditRecord,
    HistoryQueryData,
    ToolIssue,
    ToolMetrics,
    ToolResult,
)
from app.tools.common import elapsed_ms

TOOL_NAME = "query_history"
HistoryQuery = Callable[[int, int | None, int], list[HistoricalAuditRecord]]


def query_history(
    *,
    organization_id: int | None,
    audit_task_id: int | None,
    provider: HistoryQuery,
    limit: int = 10,
) -> ToolResult[HistoryQueryData]:
    started_at = perf_counter()
    if organization_id is None:
        return ToolResult(
            tool_name=TOOL_NAME,
            success=True,
            data=HistoryQueryData(source="NO_BUSINESS_CONTEXT"),
            issues=[
                ToolIssue(
                    code="HISTORY_CONTEXT_UNAVAILABLE",
                    severity="INFO",
                    message="直接运行未携带组织上下文，已跳过 Java 历史数据查询",
                )
            ],
            metrics=ToolMetrics(duration_ms=elapsed_ms(started_at)),
        )

    records = provider(organization_id, audit_task_id, limit)
    return ToolResult(
        tool_name=TOOL_NAME,
        success=True,
        data=HistoryQueryData(
            organization_id=organization_id,
            records=records,
            source="JAVA_AUDIT_HISTORY",
        ),
        metrics=ToolMetrics(
            duration_ms=elapsed_ms(started_at),
            output_rows=len(records),
        ),
    )
