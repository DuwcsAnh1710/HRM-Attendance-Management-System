import numpy as np

from app.providers.base import DetectedFace, FaceModelProvider


def generate_normalized_embedding(
    provider: FaceModelProvider,
    bgr_image: np.ndarray,
    face: DetectedFace,
) -> np.ndarray:
    vec = provider.extract_embedding(bgr_image, face)
    if vec.ndim != 1 or vec.size == 0 or not np.all(np.isfinite(vec)):
        raise ValueError("Invalid generated embedding vector")
    norm = float(np.linalg.norm(vec))
    if norm == 0.0:
        raise ValueError("Zero-norm generated embedding")
    return (vec / norm).astype(np.float32)
