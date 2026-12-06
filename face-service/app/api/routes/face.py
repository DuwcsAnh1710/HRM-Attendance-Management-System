import time
from fastapi import APIRouter, Depends, File, Form, HTTPException, UploadFile, status

from app.core.config import get_settings
from app.core.logging import logger
from app.core.security import enforce_rate_limit, verify_api_key
from app.providers.base import ModelNotLoadedError
from app.providers.selected_provider import get_face_provider
from app.schemas.face import EnrollResponse, LivenessResult, QualityResult, VerifyRequest, VerifyResponse
from app.services.face_detector import detect_faces
from app.services.face_embedding import generate_normalized_embedding
from app.services.face_liveness import get_liveness_detector
from app.services.face_matcher import MatchingValidationError, cosine_match
from app.services.face_quality import evaluate_face_quality
from app.utils.image_processing import ImageValidationError, decode_and_validate_image, decode_base64_image

router = APIRouter(
    prefix="/internal/v1/face",
    tags=["face"],
    dependencies=[Depends(verify_api_key), Depends(enforce_rate_limit)],
)


@router.post("/enroll", response_model=EnrollResponse)
async def enroll_face(
    image: UploadFile = File(...),
    request_id: str | None = Form(default=None),
    require_liveness: bool = Form(default=False),
) -> EnrollResponse:
    started = time.perf_counter()
    settings = get_settings()
    provider = get_face_provider()
    meta = provider.metadata()

    if not provider.is_loaded():
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail={"error_code": "MODEL_NOT_LOADED", "message": "Face model is not loaded"},
        )

    raw_bytes: bytes | None = None
    bgr_image = None
    try:
        raw_bytes = await image.read(settings.max_image_bytes + 1)
        if len(raw_bytes) > settings.max_image_bytes:
            raise ImageValidationError(
                "IMAGE_TOO_LARGE",
                f"Image exceeds max size of {settings.max_image_bytes} bytes",
            )
        bgr_image = decode_and_validate_image(raw_bytes, image.content_type)
        faces = detect_faces(provider, bgr_image)
        quality, failure_code = evaluate_face_quality(bgr_image, faces)
        if not quality.passed:
            elapsed = round((time.perf_counter() - started) * 1000, 2)
            logger.info("enroll request_id=%s outcome=REJECTED reason=%s", request_id, failure_code)
            return EnrollResponse(
                success=False,
                model_name=meta.model_name,
                model_version=meta.model_version,
                preprocessing_version=meta.preprocessing_version,
                quality_result=quality,
                liveness_result=LivenessResult(status="NOT_RUN", passed=False),
                processing_time_ms=elapsed,
                failure_reason=failure_code,
            )

        liveness = get_liveness_detector().check(bgr_image, faces[0], require_liveness)
        if not liveness.passed:
            elapsed = round((time.perf_counter() - started) * 1000, 2)
            reason = "LIVENESS_NOT_IMPLEMENTED" if liveness.status == "NOT_IMPLEMENTED" else "LIVENESS_FAILED"
            logger.info("enroll request_id=%s outcome=REJECTED reason=%s", request_id, reason)
            return EnrollResponse(
                success=False,
                model_name=meta.model_name,
                model_version=meta.model_version,
                preprocessing_version=meta.preprocessing_version,
                quality_result=quality,
                liveness_result=liveness,
                processing_time_ms=elapsed,
                failure_reason=reason,
            )

        embedding = generate_normalized_embedding(provider, bgr_image, faces[0])
        elapsed = round((time.perf_counter() - started) * 1000, 2)
        logger.info("enroll request_id=%s outcome=SUCCESS ms=%.2f", request_id, elapsed)
        return EnrollResponse(
            success=True,
            embedding=embedding.tolist(),
            embedding_dimension=int(embedding.shape[0]),
            model_name=meta.model_name,
            model_version=meta.model_version,
            preprocessing_version=meta.preprocessing_version,
            quality_result=quality,
            liveness_result=liveness,
            processing_time_ms=elapsed,
        )
    except ImageValidationError as exc:
        http_status = (
            status.HTTP_413_REQUEST_ENTITY_TOO_LARGE
            if exc.error_code == "IMAGE_TOO_LARGE"
            else status.HTTP_400_BAD_REQUEST
        )
        raise HTTPException(
            status_code=http_status,
            detail={"error_code": exc.error_code, "message": exc.message},
        ) from exc
    except ModelNotLoadedError as exc:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail={"error_code": "MODEL_NOT_LOADED", "message": str(exc)},
        ) from exc
    finally:
        raw_bytes = None
        bgr_image = None


@router.post("/verify", response_model=VerifyResponse)
def verify_face(payload: VerifyRequest) -> VerifyResponse:
    started = time.perf_counter()
    settings = get_settings()
    provider = get_face_provider()
    meta = provider.metadata()

    if not provider.is_loaded():
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail={"error_code": "MODEL_NOT_LOADED", "message": "Face model is not loaded"},
        )

    bgr_image = None
    probe_embedding = None
    try:
        bgr_image = decode_base64_image(payload.probe_image_base64, payload.probe_mime_type)
        faces = detect_faces(provider, bgr_image)
        quality, failure_code = evaluate_face_quality(bgr_image, faces)
        if not quality.passed:
            elapsed = round((time.perf_counter() - started) * 1000, 2)
            logger.info("verify request_id=%s outcome=REJECTED reason=%s", payload.request_id, failure_code)
            return VerifyResponse(
                face_detected=quality.face_count > 0,
                quality_passed=False,
                liveness_passed=False,
                liveness_status="NOT_RUN",
                match_result=False,
                threshold_version=settings.threshold_version,
                model_version=meta.model_version,
                processing_time_ms=elapsed,
                failure_reason=failure_code,
            )

        liveness = get_liveness_detector().check(bgr_image, faces[0], payload.require_liveness)
        if not liveness.passed:
            elapsed = round((time.perf_counter() - started) * 1000, 2)
            reason = "LIVENESS_NOT_IMPLEMENTED" if liveness.status == "NOT_IMPLEMENTED" else "LIVENESS_FAILED"
            logger.info("verify request_id=%s outcome=REJECTED reason=%s", payload.request_id, reason)
            return VerifyResponse(
                face_detected=True,
                quality_passed=True,
                liveness_passed=False,
                liveness_status=liveness.status,
                match_result=False,
                threshold_version=settings.threshold_version,
                model_version=meta.model_version,
                processing_time_ms=elapsed,
                failure_reason=reason,
            )

        probe_embedding = generate_normalized_embedding(provider, bgr_image, faces[0])
        outcome = cosine_match(
            probe_embedding=probe_embedding,
            reference_embedding=payload.reference_embedding,
            expected_model_version=payload.expected_model_version,
            active_model_version=meta.model_version,
            threshold=settings.face_match_threshold,
        )
        elapsed = round((time.perf_counter() - started) * 1000, 2)
        logger.info(
            "verify request_id=%s matched=%s ms=%.2f",
            payload.request_id,
            outcome.matched,
            elapsed,
        )
        return VerifyResponse(
            face_detected=True,
            quality_passed=True,
            liveness_passed=True,
            liveness_status=liveness.status,
            match_result=outcome.matched,
            similarity_score=outcome.similarity,
            threshold_version=settings.threshold_version,
            model_version=meta.model_version,
            processing_time_ms=elapsed,
            failure_reason=None if outcome.matched else "FACE_MISMATCH",
        )
    except ImageValidationError as exc:
        http_status = (
            status.HTTP_413_REQUEST_ENTITY_TOO_LARGE
            if exc.error_code == "IMAGE_TOO_LARGE"
            else status.HTTP_400_BAD_REQUEST
        )
        raise HTTPException(
            status_code=http_status,
            detail={"error_code": exc.error_code, "message": exc.message},
        ) from exc
    except MatchingValidationError as exc:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail={"error_code": exc.error_code, "message": exc.message},
        ) from exc
    except ModelNotLoadedError as exc:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail={"error_code": "MODEL_NOT_LOADED", "message": str(exc)},
        ) from exc
    finally:
        bgr_image = None
        probe_embedding = None
