from pathlib import Path
import cv2
import numpy as np

from app.core.config import get_settings
from app.core.logging import logger
from app.providers.base import (
    DetectedFace,
    FaceModelProvider,
    ModelMetadata,
    ModelNotLoadedError,
)


class OpenCVSFaceProvider(FaceModelProvider):
    """
    Commercial-safe CPU provider using OpenCV Zoo:
    - YuNet (MIT License) for face detection + 5-point landmarks
    - SFace (Apache-2.0 License) for alignment + 128-dim embedding
    """

    def __init__(self) -> None:
        self._detector: cv2.FaceDetectorYN | None = None
        self._recognizer: cv2.FaceRecognizerSF | None = None
        self._loaded = False

    def load(self) -> None:
        settings = get_settings()
        model_dir = Path(settings.model_dir)
        yunet_path = model_dir / settings.yunet_model_file
        sface_path = model_dir / settings.sface_model_file

        if not yunet_path.is_file() or not sface_path.is_file():
            self._loaded = False
            logger.warning(
                "Face model weights not found in %s (expected %s and %s)",
                model_dir,
                settings.yunet_model_file,
                settings.sface_model_file,
            )
            return

        self._detector = cv2.FaceDetectorYN.create(
            str(yunet_path),
            "",
            (320, 320),
            score_threshold=0.7,
            nms_threshold=0.3,
            top_k=50,
        )
        self._recognizer = cv2.FaceRecognizerSF.create(str(sface_path), "")
        self._loaded = True
        logger.info("Loaded OpenCV YuNet + SFace models on CPU")

    def is_loaded(self) -> bool:
        return self._loaded and self._detector is not None and self._recognizer is not None

    def metadata(self) -> ModelMetadata:
        settings = get_settings()
        return ModelMetadata(
            provider="opencv_sface",
            model_name="YuNet+SFace",
            model_version="sface-2021dec",
            embedding_dimension=128,
            preprocessing_version=settings.preprocessing_version,
            runtime_provider="CPUExecutionProvider",
            model_license_reference="YuNet: MIT | SFace: Apache-2.0 (opencv/opencv_zoo)",
        )

    def detect_faces(self, bgr_image: np.ndarray) -> list[DetectedFace]:
        if not self.is_loaded():
            raise ModelNotLoadedError("Face models are not loaded")

        h, w = bgr_image.shape[:2]
        self._detector.setInputSize((w, h))
        _, faces = self._detector.detect(bgr_image)
        if faces is None or len(faces) == 0:
            return []

        results: list[DetectedFace] = []
        for row in faces:
            x, y, bw, bh = int(row[0]), int(row[1]), int(row[2]), int(row[3])
            landmarks = row[4:14].reshape((5, 2)).astype(np.float32)
            conf = float(row[14])
            results.append(
                DetectedFace(
                    bbox=(x, y, bw, bh),
                    confidence=conf,
                    landmarks=landmarks,
                    raw_detection=row,
                )
            )
        return results

    def extract_embedding(self, bgr_image: np.ndarray, face: DetectedFace) -> np.ndarray:
        if not self.is_loaded():
            raise ModelNotLoadedError("Face models are not loaded")

        aligned = self._recognizer.alignCrop(bgr_image, face.raw_detection)
        feature = self._recognizer.feature(aligned)
        vec = np.asarray(feature, dtype=np.float32).reshape(-1)
        norm = float(np.linalg.norm(vec))
        if norm == 0.0 or not np.isfinite(norm):
            raise ValueError("Extracted embedding has zero or non-finite norm")
        return vec / norm


_provider_instance: FaceModelProvider | None = None


def get_face_provider() -> FaceModelProvider:
    global _provider_instance
    if _provider_instance is None:
        _provider_instance = OpenCVSFaceProvider()
    return _provider_instance


def set_face_provider(provider: FaceModelProvider | None) -> None:
    """Test hook for injecting a custom provider in unit tests."""
    global _provider_instance
    _provider_instance = provider
