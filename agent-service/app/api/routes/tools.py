from __future__ import annotations

from typing import Annotated

from fastapi import APIRouter, File, Form, UploadFile

from app.core.config import get_settings
from app.schemas.tooling import (
    AuditPreviewResponse,
    CleanedDataset,
    ParsedDataset,
    RuleDetectionData,
    ToolResult,
    ValidationData,
)
from app.services.audit_preview import run_audit_preview
from app.tools.clean_data import clean_data
from app.tools.detect_rule_anomalies import detect_rule_anomalies
from app.tools.expense_schema import ExpenseAuditPolicy, ParseLimits
from app.tools.parse_excel import parse_excel
from app.tools.validate_schema import validate_schema

router = APIRouter(prefix="/tools", tags=["financial-audit-tools"])


@router.post("/parse-excel", response_model=ToolResult[ParsedDataset])
async def parse_excel_endpoint(
    file: Annotated[UploadFile, File()],
    sheet_name: Annotated[str | None, Form()] = None,
) -> ToolResult[ParsedDataset]:
    content = await file.read()
    await file.close()
    return parse_excel(
        content,
        file.filename or "upload.xlsx",
        sheet_name=sheet_name,
        limits=_limits(),
    )


@router.post("/validate-schema", response_model=ToolResult[ValidationData])
async def validate_schema_endpoint(
    dataset: ParsedDataset,
) -> ToolResult[ValidationData]:
    return validate_schema(dataset)


@router.post("/clean-data", response_model=ToolResult[CleanedDataset])
async def clean_data_endpoint(
    dataset: ParsedDataset,
) -> ToolResult[CleanedDataset]:
    return clean_data(dataset, policy=_policy())


@router.post(
    "/detect-rule-anomalies",
    response_model=ToolResult[RuleDetectionData],
)
async def detect_rule_anomalies_endpoint(
    dataset: CleanedDataset,
) -> ToolResult[RuleDetectionData]:
    return detect_rule_anomalies(dataset, policy=_policy())


@router.post("/audit-preview", response_model=AuditPreviewResponse)
async def audit_preview_endpoint(
    file: Annotated[UploadFile, File()],
    sheet_name: Annotated[str | None, Form()] = None,
) -> AuditPreviewResponse:
    content = await file.read()
    await file.close()
    return run_audit_preview(
        content,
        file.filename or "upload.xlsx",
        sheet_name=sheet_name,
        limits=_limits(),
        policy=_policy(),
    )


def _limits() -> ParseLimits:
    settings = get_settings()
    return ParseLimits(
        max_size_bytes=settings.max_excel_size_bytes,
        max_rows=settings.max_excel_rows,
    )


def _policy() -> ExpenseAuditPolicy:
    settings = get_settings()
    return ExpenseAuditPolicy(
        high_amount_threshold=settings.high_amount_threshold,
        default_currency=settings.default_currency,
    )
