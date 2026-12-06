import cv2
import numpy as np

from app.core.config import get_settings
from app.providers.base import DetectedFace
from app.schemas.face import QualityResult


def evaluate_face_quality(
    bgr_image: np.ndarray,
    faces: list[DetectedFace],
) -> tuple[QualityResult, str | None]:
    """
    Multi-signal face quality gate:
    1. Face count (must be exactly 1)
    2. Minimum face bounding-box width
    3. Sharpness (Laplacian variance on face ROI)
    4. Brightness (mean luma on face ROI: underexposed / overexposed)
    5. Frontal pose / occlusion check via 5-point landmark symmetry
    """
    settings = get_settings()

    if len(faces) == 0:
        return (
            QualityResult(passed=False, face_count=0, reason="FACE_NOT_DETECTED"),
            "FACE_NOT_DETECTED",
        )
    if len(faces) > 1:
        return (
            QualityResult(passed=False, face_count=len(faces), reason="MULTIPLE_FACES"),
            "MULTIPLE_FACES",
        )

    face = faces[0]
    h_img, w_img = bgr_image.shape[:2]
    x, y, w, h = face.bbox
    x1 = max(0, x)
    y1 = max(0, y)
    x2 = min(w_img, x + w)
    y2 = min(h_img, y + h)

    if w < settings.min_face_size_px or x2 <= x1 or y2 <= y1:
        return (
            QualityResult(
                passed=False,
                face_count=1,
                face_width_px=w,
                reason="FACE_TOO_SMALL",
            ),
            "FACE_QUALITY_FAILED",
        )

    roi = bgr_image[y1:y2, x1:x2]
    gray = cv2.cvtColor(roi, cv2.COLOR_BGR2GRAY)
    blur_score = float(cv2.Laplacian(gray, cv2.CV_64F).var())
    brightness = float(np.mean(gray))

    # Pose asymmetry from 5 landmarks: right_eye(0), left_eye(1), nose(2)
    right_eye, left_eye, nose = face.landmarks[0], face.landmarks[1], face.landmarks[2]
    eye_dist = float(np.linalg.norm(left_eye - right_eye))
    if eye_dist < 1.0:
        pose_asym = 1.0
    else:
        d_right = float(np.linalg.norm(nose - right_eye))
        d_left = float(np.linalg.norm(nose - left_eye))
        pose_asym = abs(d_right - d_left) / eye_dist

    if blur_score < settings.min_blur_laplacian:
        return (
            QualityResult(
                passed=False,
                face_count=1,
                face_width_px=w,
                blur_score=round(blur_score, 2),
                brightness=round(brightness, 2),
                pose_asymmetry=round(pose_asym, 3),
                reason="IMAGE_BLURRY",
            ),
            "FACE_QUALITY_FAILED",
        )

    if brightness < settings.min_brightness or brightness > settings.max_brightness:
        return (
            QualityResult(
                passed=False,
                face_count=1,
                face_width_px=w,
                blur_score=round(blur_score, 2),
                brightness=round(brightness, 2),
                pose_asymmetry=round(pose_asym, 3),
                reason="LIGHTING_OUT_OF_RANGE",
            ),
            "FACE_QUALITY_FAILED",
        )

    if pose_asym > settings.max_pose_asymmetry:
        return (
            QualityResult(
                passed=False,
                face_count=1,
                face_width_px=w,
                blur_score=round(blur_score, 2),
                brightness=round(brightness, 2),
                pose_asymmetry=round(pose_asym, 3),
                reason="POSE_OR_OCCLUSION_INVALID",
            ),
            "FACE_QUALITY_FAILED",
        )

    return (
        QualityResult(
            passed=True,
            face_count=1,
            face_width_px=w,
            blur_score=round(blur_score, 2),
            brightness=round(brightness, 2),
            pose_asymmetry=round(pose_asym, 3),
        ),
        None,
    )
