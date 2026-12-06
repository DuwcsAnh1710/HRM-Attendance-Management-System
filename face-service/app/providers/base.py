from abc import ABC, abstractmethod
from dataclasses import dataclass
import numpy as np


@dataclass(frozen=True)
class DetectedFace:
    bbox: tuple[int, int, int, int]  # x, y, w, h
    confidence: float
    landmarks: np.ndarray  # shape (5, 2): right_eye, left_eye, nose, right_mouth, left_mouth
    raw_detection: np.ndarray  # raw detector row for alignment


@dataclass(frozen=True)
class ModelMetadata:
    provider: str
    model_name: str
    model_version: str
    embedding_dimension: int
    preprocessing_version: str
    runtime_provider: str
    model_license_reference: str


class ModelNotLoadedError(RuntimeError):
    pass


class FaceModelProvider(ABC):
    @abstractmethod
    def load(self) -> None:
        """Load detection and recognition weights into memory."""

    @abstractmethod
    def is_loaded(self) -> bool:
        """Return True if models are loaded and ready for inference."""

    @abstractmethod
    def metadata(self) -> ModelMetadata:
        """Return technical metadata for the active model."""

    @abstractmethod
    def detect_faces(self, bgr_image: np.ndarray) -> list[DetectedFace]:
        """Detect all faces in a BGR image."""

    @abstractmethod
    def extract_embedding(self, bgr_image: np.ndarray, face: DetectedFace) -> np.ndarray:
        """Align face and extract an L2-normalized float32 embedding."""
