from fastapi import APIRouter, Depends

from app.core.config import get_settings
from app.core.security import verify_api_key
from app.providers.selected_provider import get_face_provider
from app.schemas.common import HealthResponse, ModelInfoResponse

router = APIRouter(prefix="/internal/v1", tags=["health"])


@router.get("/health", response_model=HealthResponse)
def health() -> HealthResponse:
    settings = get_settings()
    provider = get_face_provider()
    meta = provider.metadata()
    loaded = provider.is_loaded()
    return HealthResponse(
        status="UP" if loaded else "DEGRADED",
        model_loaded=loaded,
        model_version=meta.model_version,
        device_type="CPU",
        service_version=settings.service_version,
    )


@router.get(
    "/model/info",
    response_model=ModelInfoResponse,
    dependencies=[Depends(verify_api_key)],
)
def model_info() -> ModelInfoResponse:
    meta = get_face_provider().metadata()
    return ModelInfoResponse(
        provider=meta.provider,
        model_name=meta.model_name,
        model_version=meta.model_version,
        embedding_dimension=meta.embedding_dimension,
        preprocessing_version=meta.preprocessing_version,
        runtime_provider=meta.runtime_provider,
        model_license_reference=meta.model_license_reference,
    )
