from __future__ import annotations

from dataclasses import dataclass
from decimal import Decimal

REQUIRED_COLUMNS = (
    "expense_id",
    "employee_id",
    "department",
    "expense_date",
    "expense_type",
    "amount",
    "invoice_number",
)

OPTIONAL_COLUMNS = (
    "submission_date",
    "merchant",
    "currency",
    "description",
)

HEADER_ALIASES: dict[str, tuple[str, ...]] = {
    "expense_id": ("expense_id", "报销单号", "报销编号"),
    "employee_id": ("employee_id", "员工编号", "员工工号"),
    "department": ("department", "部门", "所属部门"),
    "expense_date": ("expense_date", "费用日期", "发生日期"),
    "submission_date": ("submission_date", "提交日期", "报销日期"),
    "expense_type": ("expense_type", "费用类型", "报销类型"),
    "amount": ("amount", "金额", "金额(元)", "金额（元）", "报销金额"),
    "invoice_number": ("invoice_number", "发票号码", "发票号"),
    "merchant": ("merchant", "商户名称", "商家名称"),
    "currency": ("currency", "币种", "货币"),
    "description": ("description", "备注", "说明"),
}

TEXT_FIELDS = {
    "expense_id",
    "employee_id",
    "department",
    "expense_type",
    "invoice_number",
    "merchant",
    "currency",
    "description",
}

UPPERCASE_FIELDS = {
    "expense_id",
    "employee_id",
    "invoice_number",
    "currency",
}

DATE_FIELDS = {"expense_date", "submission_date"}

NO_INVOICE_MARKERS = {"", "N/A", "NA", "NONE", "无", "无发票"}

KNOWN_EXPENSE_TYPES = {
    "交通费",
    "住宿费",
    "办公用品",
    "业务招待",
    "差旅费",
    "培训费",
    "通讯费",
    "餐饮费",
    "其他",
}


def normalize_header(value: object) -> str:
    text = "" if value is None else str(value)
    return "".join(text.strip().replace("（", "(").replace("）", ")").split()).lower()


HEADER_LOOKUP = {
    normalize_header(alias): canonical
    for canonical, aliases in HEADER_ALIASES.items()
    for alias in aliases
}


@dataclass(frozen=True)
class ParseLimits:
    max_size_bytes: int = 10 * 1024 * 1024
    max_rows: int = 20_000


@dataclass(frozen=True)
class ExpenseAuditPolicy:
    high_amount_threshold: Decimal = Decimal("10000.00")
    default_currency: str = "CNY"
