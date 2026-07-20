from __future__ import annotations

from time import perf_counter

from app.schemas.tooling import (
    ParsedDataset,
    ToolIssue,
    ToolMetrics,
    ToolResult,
    ValidationData,
)
from app.tools.common import elapsed_ms, is_blank, parse_date, parse_decimal
from app.tools.expense_schema import DATE_FIELDS, REQUIRED_COLUMNS

TOOL_NAME = "validate_schema"


def validate_schema(dataset: ParsedDataset) -> ToolResult[ValidationData]:
    started_at = perf_counter()
    issues: list[ToolIssue] = []
    missing_columns = [column for column in REQUIRED_COLUMNS if column not in dataset.columns]
    for column in missing_columns:
        issues.append(
            ToolIssue(
                code="MISSING_REQUIRED_COLUMN",
                severity="BLOCKER",
                message=f"缺少必填列：{column}",
                field=column,
            )
        )

    for row in dataset.rows:
        for column in REQUIRED_COLUMNS:
            if column in dataset.columns and is_blank(row.values.get(column)):
                issues.append(
                    ToolIssue(
                        code="MISSING_REQUIRED_VALUE",
                        severity="ERROR",
                        message=f"第 {row.source_row} 行缺少必填值：{column}",
                        row_number=row.source_row,
                        field=column,
                    )
                )

        amount = row.values.get("amount")
        if not is_blank(amount):
            parsed_amount = parse_decimal(amount)
            if parsed_amount is None:
                issues.append(
                    ToolIssue(
                        code="INVALID_AMOUNT_FORMAT",
                        severity="ERROR",
                        message=f"第 {row.source_row} 行金额无法转换为数字",
                        row_number=row.source_row,
                        field="amount",
                        value=amount,
                    )
                )
            elif isinstance(amount, str):
                issues.append(
                    ToolIssue(
                        code="AMOUNT_NORMALIZATION_REQUIRED",
                        severity="WARNING",
                        message=f"第 {row.source_row} 行金额需要标准化",
                        row_number=row.source_row,
                        field="amount",
                        value=amount,
                    )
                )

        for field in DATE_FIELDS.intersection(dataset.columns):
            value = row.values.get(field)
            if is_blank(value):
                continue
            parsed_value = parse_date(value)
            if parsed_value is None:
                issues.append(
                    ToolIssue(
                        code="INVALID_DATE_FORMAT",
                        severity="ERROR",
                        message=f"第 {row.source_row} 行日期格式无效：{field}",
                        row_number=row.source_row,
                        field=field,
                        value=value,
                    )
                )
            elif not isinstance(value, str) or value != parsed_value.isoformat():
                issues.append(
                    ToolIssue(
                        code="DATE_NORMALIZATION_REQUIRED",
                        severity="WARNING",
                        message=f"第 {row.source_row} 行日期需要标准化：{field}",
                        row_number=row.source_row,
                        field=field,
                        value=value,
                    )
                )

    counts = {
        severity: sum(issue.severity == severity for issue in issues)
        for severity in ("BLOCKER", "ERROR", "WARNING")
    }
    validation = ValidationData(
        valid=counts["BLOCKER"] == 0 and counts["ERROR"] == 0,
        required_columns=list(REQUIRED_COLUMNS),
        missing_columns=missing_columns,
        checked_rows=len(dataset.rows),
        blocker_count=counts["BLOCKER"],
        error_count=counts["ERROR"],
        warning_count=counts["WARNING"],
    )
    return ToolResult(
        tool_name=TOOL_NAME,
        success=True,
        data=validation,
        issues=issues,
        metrics=ToolMetrics(
            duration_ms=elapsed_ms(started_at),
            input_rows=len(dataset.rows),
            output_rows=len(dataset.rows),
        ),
    )
