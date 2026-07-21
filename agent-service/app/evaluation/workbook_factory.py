from __future__ import annotations

from io import BytesIO

from openpyxl import Workbook

from app.evaluation.dataset import EvaluationDataset, EvaluationInput


def build_evaluation_workbook(
    dataset: EvaluationDataset,
    source: EvaluationInput,
) -> bytes:
    """Build the minimal XLSX input consumed by the real parse_excel tool."""

    workbook = Workbook()
    worksheet = workbook.active
    worksheet.title = source.sheet_name
    included_columns = [
        column for column in dataset.default_columns if column not in source.omit_columns
    ]
    worksheet.append([dataset.column_headers[column] for column in included_columns])
    for row in source.rows:
        values = row.model_dump(exclude_unset=True)
        worksheet.append([values.get(column) for column in included_columns])

    output = BytesIO()
    workbook.save(output)
    return output.getvalue()
