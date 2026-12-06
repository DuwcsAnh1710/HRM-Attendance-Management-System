from pydantic import BaseModel, Field


class QualityResult(BaseModel):
    passed: bool
    face_count: int
    face_width_px: int | None = None
    blur_score: float | None = None
    brightness: float | None = None
    pose_asymmetry: float | None = None
    reason: str | None = None


class LivenessResult(BaseModel):
    status: str  # PASSED | FAILED | NOT_IMPLEMENTED | NOT_RUN
    passed: bool
    detail: str | None = None


class EnrollResponse(BaseModel):
    success: bool
    embedding: list[float] | None = None
    embedding_dimension: int | None = None
    model_name: str
    model_version: str
    preprocessing_version: str
    quality_result: QualityResult
    liveness_result: LivenessResult
    processing_time_ms: float
    failure_reason: str | None = None


class VerifyRequest(BaseModel):
    probe_image_base64: str = Field(..., min_length=1)
    probe_mime_type: str = Field(default="image/jpeg")
    reference_embedding: list[float] = Field(..., min_length=1)
    expected_model_version: str = Field(..., min_length=1)
    require_liveness: bool = Field(default=False)
    request_id: str | None = None


class VerifyResponse(BaseModel):
    face_detected: bool
    quality_passed: bool
    liveness_passed: bool
    liveness_status: str
    match_result: bool
    similarity_score: float | None = None
    threshold_version: str
    model_version: str
    processing_time_ms: float
    failure_reason: str | None = None
