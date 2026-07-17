from collections.abc import AsyncIterator
from contextlib import asynccontextmanager

from fastapi import FastAPI

from app.api.router import api_router
from app.core.config import get_settings


@asynccontextmanager
async def lifespan(_: FastAPI) -> AsyncIterator[None]:
    settings = get_settings()
    # External clients will be initialized here in later phases.
    _ = settings
    yield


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
