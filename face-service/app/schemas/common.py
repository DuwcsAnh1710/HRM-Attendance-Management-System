from pydantic import BaseModel


class ErrorDetail(BaseModel):
    error_code: str
    message: str


class HealthResponse(BaseModel):
    status: str
    model_loaded: bool
    model_version: str
    device_type: str
    service_version: str


class ModelInfoResponse(BaseModel):
    provider: str
    model_name: str
    model_version: str
    embedding_dimension: int
    preprocessing_version: str
    runtime_provider: str
    model_license_reference: str
