from __future__ import annotations

from collections import Counter, defaultdict
from datetime import date
from decimal import Decimal
from time import perf_counter
from typing import Any

from openpyxl.utils import get_column_letter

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
    VALID_INVOICE_STATUS,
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
                _located_issue(
                    dataset,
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
                _located_issue(
                    dataset,
                    code="HIGH_AMOUNT",
                    severity="WARNING",
                    message=(
                        f"第 {row.source_row} 行金额超过高金额阈值 "
                        f"{active_policy.high_amount_threshold}"
                    ),
                    row_number=row.source_row,
                    field="amount",
                    value=str(amount),
                    expected_value=f"不超过 {active_policy.high_amount_threshold}",
                )
            )

        invoice_number = str(row.values.get("invoice_number") or "").strip().upper()
        invoice_status = str(row.values.get("invoice_status") or "").strip().upper()
        invalid_invoice_number = invoice_number in {
            marker.upper() for marker in NO_INVOICE_MARKERS
        }
        invalid_invoice_status = bool(invoice_status) and invoice_status not in {
            item.upper() for item in VALID_INVOICE_STATUS
        }
        if invalid_invoice_number or invalid_invoice_status:
            issues.append(
                _located_issue(
                    dataset,
                    code="NO_VALID_INVOICE",
                    severity="ERROR",
                    message=f"第 {row.source_row} 行未提供有效发票",
                    row_number=row.source_row,
                    field=("invoice_number" if invalid_invoice_number else "invoice_status"),
                    value=invoice_status or invoice_number,
                    expected_value="有效发票号码且发票状态有效",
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
                _located_issue(
                    dataset,
                    code="EXPENSE_AFTER_SUBMISSION",
                    severity="ERROR",
                    message=f"第 {row.source_row} 行费用日期晚于提交日期",
                    row_number=row.source_row,
                    field="expense_date",
                    value=expense_date.isoformat(),
                    expected_value="费用日期不晚于提交日期",
                )
            )

        if expense_date is not None and submission_date is not None:
            delay_days = (submission_date - expense_date).days
            if delay_days > active_policy.submission_deadline_days:
                issues.append(
                    _located_issue(
                        dataset,
                        code="OVERDUE_SUBMISSION",
                        severity="WARNING",
                        message=(
                            f"第 {row.source_row} 行在费用发生 {delay_days} 天后提交，"
                            f"超过 {active_policy.submission_deadline_days} 天期限"
                        ),
                        row_number=row.source_row,
                        field="submission_date",
                        value=submission_date.isoformat(),
                        expected_value=f"发生后 {active_policy.submission_deadline_days} 天内提交",
                    )
                )

        expense_type = row.values.get("expense_type")
        if not is_blank(expense_type) and str(expense_type) not in KNOWN_EXPENSE_TYPES:
            issues.append(
                _located_issue(
                    dataset,
                    code="UNKNOWN_EXPENSE_TYPE",
                    severity="WARNING",
                    message=f"第 {row.source_row} 行费用类型不在已知枚举中",
                    row_number=row.source_row,
                    field="expense_type",
                    value=expense_type,
                )
            )
        elif amount is not None:
            limit = active_policy.expense_limits.get(str(expense_type))
            if limit is not None and amount > limit:
                issues.append(
                    _located_issue(
                        dataset,
                        code="EXPENSE_LIMIT_EXCEEDED",
                        severity="ERROR",
                        message=(
                            f"第 {row.source_row} 行{expense_type}金额 {amount} "
                            f"超过单笔限额 {limit}"
                        ),
                        row_number=row.source_row,
                        field="amount",
                        value=str(amount),
                        expected_value=f"不超过 {limit}",
                    )
                )

    issues.extend(_split_reimbursement_issues(dataset, active_policy))

    counts = Counter(issue.code for issue in issues)
    high_risk_codes = {
        "DUPLICATE_EXPENSE_ID",
        "DUPLICATE_INVOICE_NUMBER",
        "NO_VALID_INVOICE",
        "NON_POSITIVE_AMOUNT",
        "EXPENSE_AFTER_SUBMISSION",
        "SUSPECTED_SPLIT_REIMBURSEMENT",
        "HIGH_AMOUNT",
    }
    if any(issue.code in high_risk_codes for issue in issues):
        risk_level = "HIGH"
    elif issues:
        risk_level = "MEDIUM"
    else:
        risk_level = "LOW"
    detection = RuleDetectionData(
        evaluated_rows=len(dataset.rows),
        risk_level=risk_level,
        audit_passed=not issues,
        counts_by_code=dict(counts),
        manual_review_required=bool(issues),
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
                _located_issue(
                    dataset,
                    code=code,
                    severity="ERROR",
                    message=f"字段 {field} 重复，涉及行：{row_numbers}",
                    row_number=row_number,
                    field=field,
                    value=value,
                    related_rows=row_numbers,
                )
            )
    return issues


def _split_reimbursement_issues(
    dataset: CleanedDataset,
    policy: ExpenseAuditPolicy,
) -> list[ToolIssue]:
    grouped: dict[tuple[str, str, str], list[tuple[date, int, Decimal]]] = defaultdict(list)
    for row in dataset.rows:
        expense_date = parse_date(row.values.get("expense_date"))
        amount = parse_decimal(row.values.get("amount"))
        expense_type = str(row.values.get("expense_type") or "").strip()
        employee_id = str(row.values.get("employee_id") or "").strip()
        merchant = str(row.values.get("merchant") or "").strip()
        if not expense_date or amount is None or amount <= 0 or not merchant:
            continue
        grouped[(employee_id, merchant, expense_type)].append(
            (expense_date, row.source_row, amount)
        )

    findings: list[ToolIssue] = []
    emitted_rows: set[int] = set()
    for (_employee, merchant, expense_type), values in grouped.items():
        values.sort(key=lambda item: (item[0], item[1]))
        limit = policy.expense_limits.get(expense_type)
        if limit is None:
            continue
        for start, (start_date, _row, _amount) in enumerate(values):
            window = [
                item
                for item in values[start:]
                if (item[0] - start_date).days <= policy.split_window_days
            ]
            if len(window) < policy.split_min_transactions:
                continue
            if any(item[2] > limit for item in window):
                continue
            total = sum((item[2] for item in window), Decimal("0"))
            if total <= limit:
                continue
            related_rows = [item[1] for item in window]
            for _date, row_number, amount in window:
                if row_number in emitted_rows:
                    continue
                emitted_rows.add(row_number)
                findings.append(
                    _located_issue(
                        dataset,
                        code="SUSPECTED_SPLIT_REIMBURSEMENT",
                        severity="BLOCKER",
                        message=(
                            f"第 {related_rows} 行在 {policy.split_window_days} 天内向"
                            f"同一商户“{merchant}”提交多笔{expense_type}，"
                            f"合计 {total} 超过限额 {limit}，疑似拆分报销"
                        ),
                        row_number=row_number,
                        field="amount",
                        value=str(amount),
                        related_rows=related_rows,
                        expected_value=f"合计不超过 {limit}",
                    )
                )
            break
    return findings


def _located_issue(
    dataset: CleanedDataset,
    *,
    code: str,
    severity: str,
    message: str,
    row_number: int | None = None,
    field: str | None = None,
    value: Any = None,
    related_rows: list[int] | None = None,
    expected_value: Any = None,
) -> ToolIssue:
    cell_reference = None
    if row_number is not None and field in dataset.columns:
        cell_reference = f"{get_column_letter(dataset.columns.index(field) + 1)}{row_number}"
    location = cell_reference or (f"row-{row_number}" if row_number else "dataset")
    finding_id = f"{code}:{dataset.sheet_name}:{location}"
    return ToolIssue(
        code=code,
        severity=severity,  # type: ignore[arg-type]
        message=message,
        row_number=row_number,
        field=field,
        value=value,
        finding_id=finding_id,
        sheet_name=dataset.sheet_name,
        cell_reference=cell_reference,
        related_rows=related_rows or [],
        expected_value=expected_value,
    )
