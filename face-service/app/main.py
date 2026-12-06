from contextlib import asynccontextmanager
from fastapi import FastAPI

from app.api.routes.face import router as face_router
from app.api.routes.health import router as health_router
from app.core.config import get_settings
from app.providers.selected_provider import get_face_provider


@asynccontextmanager
async def lifespan(_: FastAPI):
    get_face_provider().load()
    yield


def create_app() -> FastAPI:
    settings = get_settings()
    app = FastAPI(
        title=settings.service_name,
        version=settings.service_version,
        docs_url=None,
        redoc_url=None,
        openapi_url=None,
        lifespan=lifespan,
    )
    app.include_router(health_router)
    app.include_router(face_router)
    return app


app = create_app()
