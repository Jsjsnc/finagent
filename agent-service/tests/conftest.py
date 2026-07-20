from __future__ import annotations

from collections.abc import Callable
from io import BytesIO

import pytest
from openpyxl import Workbook


@pytest.fixture
def workbook_bytes() -> Callable[[list[str], list[list[object]], str], bytes]:
    def build(
        headers: list[str],
        rows: list[list[object]],
        sheet_name: str = "报销明细",
    ) -> bytes:
        workbook = Workbook()
        worksheet = workbook.active
        worksheet.title = sheet_name
        worksheet.append(headers)
        for row in rows:
            worksheet.append(row)
        output = BytesIO()
        workbook.save(output)
        return output.getvalue()

    return build
