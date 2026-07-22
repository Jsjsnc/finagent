from __future__ import annotations

from typing import Annotated, Literal

from fastapi import APIRouter, File, Form, HTTPException, Request, UploadFile, status

from app.schemas.agent import AgentRunResponse, ToolCallListResponse
from app.schemas.tooling import GeneratedReportData, ReviewContextData
from app.services.agent_runs import (
    AgentRunConflictError,
    AgentRunNotFoundError,
    AgentRunService,
    AgentRunValidationError,
)

router = APIRouter(prefix="/agent/runs", tags=["agent-runs"])


def get_agent_run_service(request: Request) -> AgentRunService:
    return request.app.state.agent_run_service


@router.post("", response_model=AgentRunResponse, status_code=status.HTTP_201_CREATED)
async def create_agent_run(
    request: Request,
    file: Annotated[UploadFile, File()],
    sheet_name: Annotated[str | None, Form()] = None,
) -> AgentRunResponse:
    content = await file.read()
    file_name = file.filename or "upload.xlsx"
    await file.close()
    return get_agent_run_service(request).create_run(
        content,
        file_name,
        sheet_name=sheet_name,
    )


@router.get("/{run_id}", response_model=AgentRunResponse)
def get_agent_run(run_id: str, request: Request) -> AgentRunResponse:
    try:
        return get_agent_run_service(request).get_run(run_id)
    except AgentRunNotFoundError as exception:
        raise HTTPException(status_code=404, detail=str(exception)) from exception


@router.post("/{run_id}/resume", response_model=AgentRunResponse)
async def resume_agent_run(
    run_id: str,
    request: Request,
    action: Annotated[
        Literal["APPROVE", "REJECT", "REPLACE_FILE", "COMPLETE_REVIEW"], Form()
    ],
    reviewer: Annotated[str, Form(min_length=1, max_length=100)],
    comment: Annotated[str | None, Form(max_length=500)] = None,
    sheet_name: Annotated[str | None, Form()] = None,
    replacement_file: Annotated[UploadFile | None, File()] = None,
) -> AgentRunResponse:
    content = None
    file_name = None
    if replacement_file is not None:
        content = await replacement_file.read()
        file_name = replacement_file.filename
        await replacement_file.close()
    try:
        return get_agent_run_service(request).resume_run(
            run_id,
            action=action,
            reviewer=reviewer,
            comment=comment,
            replacement_content=content,
            replacement_file_name=file_name,
            sheet_name=sheet_name,
        )
    except AgentRunNotFoundError as exception:
        raise HTTPException(status_code=404, detail=str(exception)) from exception
    except AgentRunConflictError as exception:
        raise HTTPException(status_code=409, detail=str(exception)) from exception
    except AgentRunValidationError as exception:
        raise HTTPException(status_code=422, detail=str(exception)) from exception


@router.get("/{run_id}/tool-calls", response_model=ToolCallListResponse)
def list_agent_tool_calls(run_id: str, request: Request) -> ToolCallListResponse:
    try:
        return get_agent_run_service(request).list_tool_calls(run_id)
    except AgentRunNotFoundError as exception:
        raise HTTPException(status_code=404, detail=str(exception)) from exception


@router.get("/{run_id}/report", response_model=GeneratedReportData)
def get_agent_report(run_id: str, request: Request) -> GeneratedReportData:
    try:
        return get_agent_run_service(request).get_generated_report(run_id)
    except AgentRunNotFoundError as exception:
        raise HTTPException(status_code=404, detail=str(exception)) from exception
    except AgentRunConflictError as exception:
        raise HTTPException(status_code=409, detail=str(exception)) from exception


@router.get("/{run_id}/review-context", response_model=ReviewContextData)
def get_agent_review_context(run_id: str, request: Request) -> ReviewContextData:
    try:
        return get_agent_run_service(request).get_review_context(run_id)
    except AgentRunNotFoundError as exception:
        raise HTTPException(status_code=404, detail=str(exception)) from exception
