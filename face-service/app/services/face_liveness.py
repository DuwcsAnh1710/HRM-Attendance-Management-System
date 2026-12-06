from abc import ABC, abstractmethod
import numpy as np

from app.core.config import get_settings
from app.providers.base import DetectedFace
from app.schemas.face import LivenessResult


class FaceLivenessDetector(ABC):
    @abstractmethod
    def check(self, bgr_image: np.ndarray, face: DetectedFace, require_liveness: bool) -> LivenessResult:
        """Evaluate anti-spoofing liveness. Must NEVER fabricate PASSED."""


class HonestPlaceholderLivenessDetector(FaceLivenessDetector):
    """
    No anti-spoofing neural model is integrated yet.
    - When require_liveness=True: returns NOT_IMPLEMENTED (passed=False) so callers reject.
    - When require_liveness=False: returns NOT_RUN (passed=True, policy did not require liveness).
    """

    def check(self, bgr_image: np.ndarray, face: DetectedFace, require_liveness: bool) -> LivenessResult:
        settings = get_settings()
        if require_liveness:
            return LivenessResult(
                status="NOT_IMPLEMENTED",
                passed=False,
                detail=f"Liveness mode '{settings.liveness_mode}' has no verified anti-spoofing model",
            )
        return LivenessResult(
            status="NOT_RUN",
            passed=True,
            detail="Liveness check not required by policy",
        )


def get_liveness_detector() -> FaceLivenessDetector:
    return HonestPlaceholderLivenessDetector()
