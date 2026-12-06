from dataclasses import dataclass
import numpy as np


class MatchingValidationError(Exception):
    def __init__(self, error_code: str, message: str):
        super().__init__(message)
        self.error_code = error_code
        self.message = message


@dataclass(frozen=True)
class MatchOutcome:
    matched: bool
    similarity: float


def cosine_match(
    probe_embedding: np.ndarray,
    reference_embedding: list[float],
    expected_model_version: str,
    active_model_version: str,
    threshold: float,
) -> MatchOutcome:
    if expected_model_version != active_model_version:
        raise MatchingValidationError(
            "MODEL_VERSION_MISMATCH",
            f"Expected model '{expected_model_version}' but active model is '{active_model_version}'",
        )

    if not reference_embedding:
        raise MatchingValidationError("EMBEDDING_INVALID", "Reference embedding is empty")

    ref = np.asarray(reference_embedding, dtype=np.float32)
    if ref.ndim != 1 or ref.shape[0] != probe_embedding.shape[0]:
        raise MatchingValidationError(
            "EMBEDDING_INVALID",
            f"Embedding dimension mismatch: expected {probe_embedding.shape[0]}, got {ref.shape[0] if ref.ndim == 1 else ref.shape}",
        )

    if not np.all(np.isfinite(ref)) or not np.all(np.isfinite(probe_embedding)):
        raise MatchingValidationError("EMBEDDING_INVALID", "Embedding contains NaN or Inf")

    ref_norm = float(np.linalg.norm(ref))
    probe_norm = float(np.linalg.norm(probe_embedding))
    if ref_norm == 0.0 or probe_norm == 0.0:
        raise MatchingValidationError("EMBEDDING_INVALID", "Embedding has zero norm")

    similarity = float(np.dot(probe_embedding, ref) / (probe_norm * ref_norm))
    similarity = max(-1.0, min(1.0, similarity))
    return MatchOutcome(matched=similarity >= threshold, similarity=round(similarity, 6))
