from collections.abc import AsyncIterator
from contextlib import asynccontextmanager

from fastapi import FastAPI

from app.api.router import api_router
from app.core.config import get_settings
from app.integration.handler import AgentRequestHandler
from app.integration.java_file_client import JavaFileClient
from app.integration.rabbitmq import RabbitMqWorker
from app.integration.repository import IntegrationMessageRepository
from app.services.agent_runs import AgentRunService


@asynccontextmanager
async def lifespan(application: FastAPI) -> AsyncIterator[None]:
    settings = get_settings()
    service = AgentRunService.from_settings(settings)
    application.state.agent_run_service = service
    worker = None
    if settings.rabbitmq_enabled:
        integration_repository = IntegrationMessageRepository(settings.agent_checkpoint_db)
        handler = AgentRequestHandler(
            agent_runs=service,
            file_client=JavaFileClient(
                base_url=settings.java_service_base_url,
                service_token=settings.internal_service_token,
            ),
            repository=integration_repository,
        )
        worker = RabbitMqWorker(settings=settings, handler=handler)
        await worker.start()
        application.state.rabbitmq_worker = worker
    try:
        yield
    finally:
        if worker is not None:
            await worker.close()
        service.close()


def create_app() -> FastAPI:
    settings = get_settings()
    application = FastAPI(
        title="FinAgent Agent Service",
        version=settings.app_version,
        description="LangGraph workflow and financial audit tool service",
        lifespan=lifespan,
    )
    application.include_router(api_router, prefix=settings.api_prefix)
    return application


app = create_app()
