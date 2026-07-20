from __future__ import annotations

from hashlib import sha256
from io import BytesIO
from pathlib import Path
from time import perf_counter
from zipfile import BadZipFile

import pandas as pd

from app.schemas.tooling import DataRow, ParsedDataset, ToolIssue, ToolMetrics, ToolResult
from app.tools.common import elapsed_ms, failed_result, json_safe
from app.tools.expense_schema import HEADER_LOOKUP, ParseLimits, normalize_header

TOOL_NAME = "parse_excel"


def parse_excel(
    content: bytes,
    file_name: str,
    *,
    sheet_name: str | None = None,
    limits: ParseLimits | None = None,
) -> ToolResult[ParsedDataset]:
    started_at = perf_counter()
    active_limits = limits or ParseLimits()

    if not content:
        return failed_result(TOOL_NAME, started_at, "EMPTY_FILE", "上传的 Excel 文件为空")
    if len(content) > active_limits.max_size_bytes:
        return failed_result(
            TOOL_NAME,
            started_at,
            "FILE_TOO_LARGE",
            f"Excel 文件不能超过 {active_limits.max_size_bytes} 字节",
        )
    if Path(file_name).suffix.lower() != ".xlsx":
        return failed_result(
            TOOL_NAME,
            started_at,
            "UNSUPPORTED_FILE_TYPE",
            "当前阶段只支持 .xlsx 文件",
        )

    try:
        excel_file = pd.ExcelFile(BytesIO(content), engine="openpyxl")
        if not excel_file.sheet_names:
            return failed_result(TOOL_NAME, started_at, "EMPTY_WORKBOOK", "Excel 中没有工作表")
        selected_sheet = sheet_name or excel_file.sheet_names[0]
        if selected_sheet not in excel_file.sheet_names:
            return failed_result(
                TOOL_NAME,
                started_at,
                "SHEET_NOT_FOUND",
                f"工作表不存在：{selected_sheet}",
            )
        dataframe = pd.read_excel(
            excel_file,
            sheet_name=selected_sheet,
            dtype=object,
        )
    except (ValueError, OSError, KeyError, BadZipFile) as exception:
        return failed_result(
            TOOL_NAME,
            started_at,
            "INVALID_EXCEL_FILE",
            f"Excel 文件无法解析：{exception}",
        )

    dataframe = dataframe.dropna(how="all")
    if len(dataframe.index) > active_limits.max_rows:
        return failed_result(
            TOOL_NAME,
            started_at,
            "TOO_MANY_ROWS",
            f"单个工作表不能超过 {active_limits.max_rows} 行数据",
        )
    if len(dataframe.columns) == 0:
        return failed_result(TOOL_NAME, started_at, "MISSING_HEADER", "Excel 缺少表头")

    source_columns = [str(column).strip() for column in dataframe.columns]
    mapped_columns: list[str] = []
    column_mapping: dict[str, str] = {}
    unmapped_columns: list[str] = []
    canonical_seen: set[str] = set()
    for position, source_column in enumerate(source_columns, start=1):
        source_name = source_column or f"unnamed_column_{position}"
        canonical = HEADER_LOOKUP.get(normalize_header(source_name), source_name)
        if canonical in canonical_seen:
            return failed_result(
                TOOL_NAME,
                started_at,
                "DUPLICATE_CANONICAL_COLUMN",
                f"多个表头映射到同一字段：{canonical}",
            )
        canonical_seen.add(canonical)
        mapped_columns.append(canonical)
        column_mapping[source_name] = canonical
        if canonical == source_name and normalize_header(source_name) not in HEADER_LOOKUP:
            unmapped_columns.append(source_name)

    dataframe.columns = mapped_columns
    rows = [
        DataRow(
            source_row=int(index) + 2,
            values={column: json_safe(value) for column, value in series.items()},
        )
        for index, series in dataframe.iterrows()
    ]
    issues = [
        ToolIssue(
            code="UNMAPPED_COLUMN",
            severity="WARNING",
            message=f"未识别的扩展字段将按原表头保留：{column}",
            field=column,
        )
        for column in unmapped_columns
    ]
    dataset = ParsedDataset(
        file_name=Path(file_name).name,
        sha256=sha256(content).hexdigest(),
        sheet_name=selected_sheet,
        source_columns=source_columns,
        columns=mapped_columns,
        column_mapping=column_mapping,
        unmapped_columns=unmapped_columns,
        rows=rows,
    )
    return ToolResult(
        tool_name=TOOL_NAME,
        success=True,
        data=dataset,
        issues=issues,
        metrics=ToolMetrics(
            duration_ms=elapsed_ms(started_at),
            input_rows=len(rows),
            output_rows=len(rows),
        ),
    )
