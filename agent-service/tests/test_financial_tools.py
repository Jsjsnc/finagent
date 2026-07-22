from __future__ import annotations

from collections.abc import Callable
from copy import deepcopy
from datetime import date
from decimal import Decimal
from pathlib import Path

from app.schemas.tooling import DataRow, ParsedDataset
from app.tools.clean_data import clean_data
from app.tools.detect_rule_anomalies import detect_rule_anomalies
from app.tools.expense_schema import ExpenseAuditPolicy, ParseLimits
from app.tools.parse_excel import parse_excel
from app.tools.validate_schema import validate_schema

CHINESE_HEADERS = [
    "报销单号",
    "员工编号",
    "部门",
    "费用日期",
    "提交日期",
    "费用类型",
    "金额（元）",
    "发票号码",
    "商户名称",
    "币种",
    "备注",
]


def test_parse_excel_maps_chinese_headers_and_preserves_source_row(
    workbook_bytes: Callable[[list[str], list[list[object]], str], bytes],
) -> None:
    content = workbook_bytes(
        CHINESE_HEADERS,
        [
            [
                "BX001",
                "E001",
                "财务部",
                date(2026, 7, 1),
                date(2026, 7, 2),
                "交通费",
                86.5,
                "FP001",
                "地铁",
                "CNY",
                "客户拜访",
            ]
        ],
    )

    result = parse_excel(content, "expenses.xlsx")

    assert result.success is True
    assert result.data is not None
    assert result.data.column_mapping["报销单号"] == "expense_id"
    assert result.data.column_mapping["金额（元）"] == "amount"
    assert result.data.rows[0].source_row == 2
    assert result.data.rows[0].values["expense_date"] == "2026-07-01"
    assert len(result.data.sha256) == 64


def test_parse_excel_rejects_unsupported_type_and_row_limit(
    workbook_bytes: Callable[[list[str], list[list[object]], str], bytes],
) -> None:
    content = workbook_bytes(CHINESE_HEADERS, [["value"] * len(CHINESE_HEADERS)] * 2)

    unsupported = parse_excel(content, "expenses.xls")
    too_many = parse_excel(
        content,
        "expenses.xlsx",
        limits=ParseLimits(max_size_bytes=1024 * 1024, max_rows=1),
    )

    assert unsupported.error is not None
    assert unsupported.error.code == "UNSUPPORTED_FILE_TYPE"
    assert too_many.error is not None
    assert too_many.error.code == "TOO_MANY_ROWS"


def test_validate_schema_reports_missing_columns_and_invalid_cells() -> None:
    dataset = parsed_dataset(
        columns=[
            "expense_id",
            "employee_id",
            "department",
            "expense_date",
            "expense_type",
            "amount",
        ],
        values={
            "expense_id": "",
            "employee_id": "E001",
            "department": "财务部",
            "expense_date": "not-a-date",
            "expense_type": "交通费",
            "amount": "not-money",
        },
    )

    result = validate_schema(dataset)

    assert result.success is True
    assert result.data is not None
    assert result.data.valid is False
    assert result.data.missing_columns == ["invoice_number"]
    assert {issue.code for issue in result.issues} >= {
        "MISSING_REQUIRED_COLUMN",
        "MISSING_REQUIRED_VALUE",
        "INVALID_DATE_FORMAT",
        "INVALID_AMOUNT_FORMAT",
    }


def test_clean_data_is_non_destructive_and_records_changes() -> None:
    dataset = parsed_dataset(
        values={
            "expense_id": " bx001 ",
            "employee_id": " e001 ",
            "department": " 财务部  ",
            "expense_date": "2026/07/01",
            "submission_date": "2026年07月02日",
            "expense_type": " 交通费 ",
            "amount": "￥1,200.5",
            "invoice_number": " fp001 ",
            "description": " 客户   拜访 ",
        }
    )
    original = deepcopy(dataset.model_dump())

    result = clean_data(dataset)

    assert result.success is True
    assert result.data is not None
    values = result.data.rows[0].values
    assert values["expense_id"] == "BX001"
    assert values["amount"] == "1200.50"
    assert values["expense_date"] == "2026-07-01"
    assert values["submission_date"] == "2026-07-02"
    assert values["description"] == "客户 拜访"
    assert values["currency"] == "CNY"
    assert result.metrics.change_count == len(result.data.changes)
    assert dataset.model_dump() == original


def test_detect_rule_anomalies_finds_duplicates_amount_and_date_conflict() -> None:
    base = parsed_dataset(
        values={
            "expense_id": "BX001",
            "employee_id": "E001",
            "department": "财务部",
            "expense_date": "2026-07-03",
            "submission_date": "2026-07-02",
            "expense_type": "未知费用",
            "amount": "15000.00",
            "invoice_number": "FP001",
        }
    )
    base.rows.append(
        DataRow(
            source_row=3,
            values={
                **base.rows[0].values,
                "employee_id": "E002",
                "amount": "-5.00",
            },
        )
    )
    cleaned = clean_data(base).data
    assert cleaned is not None

    result = detect_rule_anomalies(
        cleaned,
        policy=ExpenseAuditPolicy(high_amount_threshold=Decimal("10000")),
    )

    assert result.success is True
    assert result.data is not None
    assert result.data.audit_passed is False
    assert result.data.risk_level == "HIGH"
    assert result.data.counts_by_code == {
        "DUPLICATE_EXPENSE_ID": 2,
        "DUPLICATE_INVOICE_NUMBER": 2,
        "HIGH_AMOUNT": 1,
        "EXPENSE_AFTER_SUBMISSION": 2,
        "UNKNOWN_EXPENSE_TYPE": 2,
        "NON_POSITIVE_AMOUNT": 1,
    }


def test_detect_rule_anomalies_locates_invoice_deadline_and_limit_findings() -> None:
    dataset = parsed_dataset(
        values={
            "expense_id": "BX-COMPLIANCE-001",
            "employee_id": "E001",
            "department": "销售部",
            "expense_date": "2026-05-01",
            "submission_date": "2026-06-15",
            "expense_type": "住宿费",
            "amount": "650.00",
            "invoice_number": "无发票",
            "invoice_status": "",
            "merchant": "示例酒店",
        }
    )
    cleaned = clean_data(dataset).data
    assert cleaned is not None

    result = detect_rule_anomalies(cleaned)

    assert result.data is not None
    assert result.data.audit_passed is False
    assert result.data.manual_review_required is True
    assert result.data.counts_by_code == {
        "NO_VALID_INVOICE": 1,
        "OVERDUE_SUBMISSION": 1,
        "EXPENSE_LIMIT_EXCEEDED": 1,
    }
    issues = {issue.code: issue for issue in result.issues}
    assert issues["NO_VALID_INVOICE"].cell_reference == "H2"
    assert issues["OVERDUE_SUBMISSION"].cell_reference == "E2"
    assert issues["EXPENSE_LIMIT_EXCEEDED"].cell_reference == "G2"
    assert issues["NO_VALID_INVOICE"].finding_id == (
        "NO_VALID_INVOICE:报销明细:H2"
    )
    assert issues["EXPENSE_LIMIT_EXCEEDED"].expected_value == "不超过 500.00"


def test_detect_rule_anomalies_finds_split_reimbursement_and_related_rows() -> None:
    dataset = parsed_dataset(
        values={
            "expense_id": "BX-SPLIT-001",
            "employee_id": "E002",
            "department": "市场部",
            "expense_date": "2026-07-01",
            "submission_date": "2026-07-02",
            "expense_type": "餐饮费",
            "amount": "120.00",
            "invoice_number": "FP-SPLIT-001",
            "invoice_status": "有效",
            "merchant": "示例餐厅",
        }
    )
    dataset.rows.append(
        DataRow(
            source_row=3,
            values={
                **dataset.rows[0].values,
                "expense_id": "BX-SPLIT-002",
                "expense_date": "2026-07-02",
                "amount": "110.00",
                "invoice_number": "FP-SPLIT-002",
            },
        )
    )
    cleaned = clean_data(dataset).data
    assert cleaned is not None

    result = detect_rule_anomalies(cleaned)

    split_issues = [
        issue for issue in result.issues if issue.code == "SUSPECTED_SPLIT_REIMBURSEMENT"
    ]
    assert result.data is not None
    assert result.data.risk_level == "HIGH"
    assert result.data.manual_review_required is True
    assert [issue.cell_reference for issue in split_issues] == ["G2", "G3"]
    assert all(issue.related_rows == [2, 3] for issue in split_issues)
    assert all(issue.expected_value == "合计不超过 200.00" for issue in split_issues)


def test_public_demo_workbook_matches_documented_compliance_findings() -> None:
    workbook_path = (
        Path(__file__).resolve().parents[2]
        / "data"
        / "synthetic"
        / "synthetic_expense_audit_cases.xlsx"
    )
    parsed = parse_excel(workbook_path.read_bytes(), workbook_path.name)
    assert parsed.success is True
    assert parsed.data is not None
    validation = validate_schema(parsed.data)
    assert validation.data is not None
    assert validation.data.valid is True
    cleaned = clean_data(parsed.data)
    assert cleaned.data is not None

    detected = detect_rule_anomalies(cleaned.data)

    assert detected.data is not None
    assert detected.data.risk_level == "HIGH"
    assert detected.data.manual_review_required is True
    assert detected.data.counts_by_code == {
        "NO_VALID_INVOICE": 1,
        "OVERDUE_SUBMISSION": 1,
        "EXPENSE_LIMIT_EXCEEDED": 1,
        "EXPENSE_AFTER_SUBMISSION": 1,
        "NON_POSITIVE_AMOUNT": 1,
        "DUPLICATE_INVOICE_NUMBER": 2,
        "SUSPECTED_SPLIT_REIMBURSEMENT": 2,
    }
    assert {issue.cell_reference for issue in detected.issues} == {
        "H3",
        "E4",
        "G5",
        "D6",
        "G7",
        "H8",
        "H9",
        "G10",
        "G11",
    }

    low_risk = parse_excel(
        workbook_path.read_bytes(),
        workbook_path.name,
        sheet_name="低风险样例",
    )
    assert low_risk.data is not None
    low_risk_cleaned = clean_data(low_risk.data)
    assert low_risk_cleaned.data is not None
    low_risk_detection = detect_rule_anomalies(low_risk_cleaned.data)
    assert low_risk_detection.data is not None
    assert low_risk_detection.data.audit_passed is True
    assert low_risk_detection.issues == []


def parsed_dataset(
    *,
    columns: list[str] | None = None,
    values: dict[str, object] | None = None,
) -> ParsedDataset:
    default_values: dict[str, object] = {
        "expense_id": "BX001",
        "employee_id": "E001",
        "department": "财务部",
        "expense_date": "2026-07-01",
        "submission_date": "2026-07-02",
        "expense_type": "交通费",
        "amount": 86.5,
        "invoice_number": "FP001",
        "merchant": "地铁",
        "description": "客户拜访",
    }
    if values is not None:
        default_values = values
    active_columns = columns or list(default_values)
    return ParsedDataset(
        file_name="expenses.xlsx",
        sha256="a" * 64,
        sheet_name="报销明细",
        source_columns=active_columns,
        columns=active_columns,
        column_mapping={column: column for column in active_columns},
        rows=[DataRow(source_row=2, values=default_values)],
    )
