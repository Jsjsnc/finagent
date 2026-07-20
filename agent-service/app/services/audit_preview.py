from __future__ import annotations

from app.schemas.tooling import AuditPreviewResponse
from app.tools.clean_data import clean_data
from app.tools.detect_rule_anomalies import detect_rule_anomalies
from app.tools.expense_schema import ExpenseAuditPolicy, ParseLimits
from app.tools.parse_excel import parse_excel
from app.tools.validate_schema import validate_schema


def run_audit_preview(
    content: bytes,
    file_name: str,
    *,
    sheet_name: str | None = None,
    limits: ParseLimits | None = None,
    policy: ExpenseAuditPolicy | None = None,
) -> AuditPreviewResponse:
    parse_result = parse_excel(
        content,
        file_name,
        sheet_name=sheet_name,
        limits=limits,
    )
    if not parse_result.success or parse_result.data is None:
        return AuditPreviewResponse(
            execution_success=False,
            stopped_after="parse_excel",
            parse=parse_result,
        )

    validation_result = validate_schema(parse_result.data)
    if validation_result.data is None or not validation_result.data.valid:
        return AuditPreviewResponse(
            execution_success=True,
            audit_passed=False,
            stopped_after="validate_schema",
            parse=parse_result,
            validation=validation_result,
        )

    cleaning_result = clean_data(parse_result.data, policy=policy)
    if not cleaning_result.success or cleaning_result.data is None:
        return AuditPreviewResponse(
            execution_success=False,
            stopped_after="clean_data",
            parse=parse_result,
            validation=validation_result,
            cleaning=cleaning_result,
        )

    anomaly_result = detect_rule_anomalies(cleaning_result.data, policy=policy)
    audit_passed = anomaly_result.data.audit_passed if anomaly_result.data else None
    return AuditPreviewResponse(
        execution_success=anomaly_result.success,
        audit_passed=audit_passed,
        stopped_after=None,
        parse=parse_result,
        validation=validation_result,
        cleaning=cleaning_result,
        anomaly_detection=anomaly_result,
    )
