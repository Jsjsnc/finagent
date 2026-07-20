from __future__ import annotations

from collections import Counter, defaultdict
from decimal import Decimal
from time import perf_counter
from typing import Any

from app.schemas.tooling import (
    CleanedDataset,
    RuleDetectionData,
    ToolIssue,
    ToolMetrics,
    ToolResult,
)
from app.tools.common import elapsed_ms, is_blank, parse_date, parse_decimal
from app.tools.expense_schema import (
    KNOWN_EXPENSE_TYPES,
    NO_INVOICE_MARKERS,
    ExpenseAuditPolicy,
)

TOOL_NAME = "detect_rule_anomalies"


def detect_rule_anomalies(
    dataset: CleanedDataset,
    *,
    policy: ExpenseAuditPolicy | None = None,
) -> ToolResult[RuleDetectionData]:
    started_at = perf_counter()
    active_policy = policy or ExpenseAuditPolicy()
    issues: list[ToolIssue] = []

    issues.extend(_duplicate_issues(dataset, "expense_id", "DUPLICATE_EXPENSE_ID"))
    issues.extend(
        _duplicate_issues(
            dataset,
            "invoice_number",
            "DUPLICATE_INVOICE_NUMBER",
            ignored=NO_INVOICE_MARKERS,
        )
    )

    for row in dataset.rows:
        amount = parse_decimal(row.values.get("amount"))
        if amount is not None and amount <= Decimal("0"):
            issues.append(
                ToolIssue(
                    code="NON_POSITIVE_AMOUNT",
                    severity="ERROR",
                    message=f"第 {row.source_row} 行报销金额必须大于 0",
                    row_number=row.source_row,
                    field="amount",
                    value=str(amount),
                )
            )
        if amount is not None and amount > active_policy.high_amount_threshold:
            issues.append(
                ToolIssue(
                    code="HIGH_AMOUNT",
                    severity="WARNING",
                    message=(
                        f"第 {row.source_row} 行金额超过高金额阈值 "
                        f"{active_policy.high_amount_threshold}"
                    ),
                    row_number=row.source_row,
                    field="amount",
                    value=str(amount),
                )
            )

        expense_date = parse_date(row.values.get("expense_date"))
        submission_date = parse_date(row.values.get("submission_date"))
        if (
            expense_date is not None
            and submission_date is not None
            and expense_date > submission_date
        ):
            issues.append(
                ToolIssue(
                    code="EXPENSE_AFTER_SUBMISSION",
                    severity="ERROR",
                    message=f"第 {row.source_row} 行费用日期晚于提交日期",
                    row_number=row.source_row,
                    field="expense_date",
                    value=expense_date.isoformat(),
                )
            )

        expense_type = row.values.get("expense_type")
        if not is_blank(expense_type) and str(expense_type) not in KNOWN_EXPENSE_TYPES:
            issues.append(
                ToolIssue(
                    code="UNKNOWN_EXPENSE_TYPE",
                    severity="WARNING",
                    message=f"第 {row.source_row} 行费用类型不在已知枚举中",
                    row_number=row.source_row,
                    field="expense_type",
                    value=expense_type,
                )
            )

    counts = Counter(issue.code for issue in issues)
    has_error = any(issue.severity in {"ERROR", "BLOCKER"} for issue in issues)
    has_high_amount = any(issue.code == "HIGH_AMOUNT" for issue in issues)
    if has_error or has_high_amount:
        risk_level = "HIGH"
    elif issues:
        risk_level = "MEDIUM"
    else:
        risk_level = "LOW"
    detection = RuleDetectionData(
        evaluated_rows=len(dataset.rows),
        risk_level=risk_level,
        audit_passed=not has_error,
        counts_by_code=dict(counts),
    )
    return ToolResult(
        tool_name=TOOL_NAME,
        success=True,
        data=detection,
        issues=issues,
        metrics=ToolMetrics(
            duration_ms=elapsed_ms(started_at),
            input_rows=len(dataset.rows),
            output_rows=len(dataset.rows),
        ),
    )


def _duplicate_issues(
    dataset: CleanedDataset,
    field: str,
    code: str,
    *,
    ignored: set[str] | None = None,
) -> list[ToolIssue]:
    rows_by_value: dict[str, list[int]] = defaultdict(list)
    ignored_values = {value.upper() for value in (ignored or set())}
    for row in dataset.rows:
        value: Any = row.values.get(field)
        if is_blank(value):
            continue
        normalized = str(value).strip().upper()
        if normalized in ignored_values:
            continue
        rows_by_value[normalized].append(row.source_row)

    issues: list[ToolIssue] = []
    for value, row_numbers in rows_by_value.items():
        if len(row_numbers) < 2:
            continue
        for row_number in row_numbers:
            issues.append(
                ToolIssue(
                    code=code,
                    severity="ERROR",
                    message=f"字段 {field} 重复，涉及行：{row_numbers}",
                    row_number=row_number,
                    field=field,
                    value=value,
                )
            )
    return issues
