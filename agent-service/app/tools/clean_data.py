from __future__ import annotations

from copy import deepcopy
from decimal import Decimal
from time import perf_counter
from typing import Any

from app.schemas.tooling import (
    CleanedDataset,
    DataChange,
    DataRow,
    ParsedDataset,
    ToolMetrics,
    ToolResult,
)
from app.tools.common import elapsed_ms, is_blank, normalize_text, parse_date, parse_decimal
from app.tools.expense_schema import (
    DATE_FIELDS,
    TEXT_FIELDS,
    UPPERCASE_FIELDS,
    ExpenseAuditPolicy,
)

TOOL_NAME = "clean_data"


def clean_data(
    dataset: ParsedDataset,
    *,
    policy: ExpenseAuditPolicy | None = None,
) -> ToolResult[CleanedDataset]:
    started_at = perf_counter()
    active_policy = policy or ExpenseAuditPolicy()
    rows = deepcopy(dataset.rows)
    changes: list[DataChange] = []
    columns = list(dataset.columns)
    if "currency" not in columns:
        columns.append("currency")

    for row in rows:
        for field in TEXT_FIELDS.intersection(row.values):
            before = row.values.get(field)
            after = normalize_text(before)
            if after is not None and field in UPPERCASE_FIELDS:
                after = after.upper()
            _apply_change(row, changes, field, before, after, "NORMALIZE_TEXT")

        amount = row.values.get("amount")
        parsed_amount = parse_decimal(amount)
        if parsed_amount is not None:
            normalized_amount = format(parsed_amount.quantize(Decimal("0.01")), "f")
            _apply_change(
                row,
                changes,
                "amount",
                amount,
                normalized_amount,
                "NORMALIZE_AMOUNT",
            )

        for field in DATE_FIELDS.intersection(row.values):
            before = row.values.get(field)
            parsed_value = parse_date(before)
            if parsed_value is not None:
                _apply_change(
                    row,
                    changes,
                    field,
                    before,
                    parsed_value.isoformat(),
                    "NORMALIZE_DATE",
                )

        currency = row.values.get("currency")
        if is_blank(currency):
            _apply_change(
                row,
                changes,
                "currency",
                currency,
                active_policy.default_currency,
                "APPLY_DEFAULT_CURRENCY",
            )

    cleaned = CleanedDataset(
        file_name=dataset.file_name,
        sha256=dataset.sha256,
        sheet_name=dataset.sheet_name,
        columns=columns,
        rows=rows,
        changes=changes,
    )
    return ToolResult(
        tool_name=TOOL_NAME,
        success=True,
        data=cleaned,
        metrics=ToolMetrics(
            duration_ms=elapsed_ms(started_at),
            input_rows=len(dataset.rows),
            output_rows=len(rows),
            change_count=len(changes),
        ),
    )


def _apply_change(
    row: DataRow,
    changes: list[DataChange],
    field: str,
    before: Any,
    after: Any,
    reason: str,
) -> None:
    if before == after:
        return
    row.values[field] = after
    changes.append(
        DataChange(
            row_number=row.source_row,
            field=field,
            before=before,
            after=after,
            reason=reason,
        )
    )
