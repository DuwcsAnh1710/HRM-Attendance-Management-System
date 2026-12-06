import numpy as np

from app.providers.base import DetectedFace, FaceModelProvider


def detect_faces(provider: FaceModelProvider, bgr_image: np.ndarray) -> list[DetectedFace]:
    return provider.detect_faces(bgr_image)
