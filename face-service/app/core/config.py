from functools import lru_cache
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", env_file_encoding="utf-8", extra="ignore")

    service_name: str = "hrms-face-service"
    service_version: str = "1.0.0"
    host: str = "0.0.0.0"
    port: int = 8001

    # Internal API key (must be provided via env in non-dev environments)
    face_api_key: str = ""

    # Model provider
    model_provider: str = "opencv_sface"
    model_dir: str = "models"
    yunet_model_file: str = "face_detection_yunet_2023mar.onnx"
    sface_model_file: str = "face_recognition_sface_2021dec.onnx"
    preprocessing_version: str = "yunet-align-v1"

    # Face matching threshold (calibrated externally; never hardcode in callers)
    face_match_threshold: float = 0.363
    threshold_version: str = "sface-cosine-v1"

    # Security & Image validation
    max_image_bytes: int = 5 * 1024 * 1024
    max_image_pixels: int = 16_000_000
    allowed_mime_types: str = "image/jpeg,image/png"
    rate_limit_per_minute: int = 120

    # Quality thresholds
    min_face_size_px: int = 80
    min_blur_laplacian: float = 40.0
    min_brightness: float = 35.0
    max_brightness: float = 225.0
    max_pose_asymmetry: float = 0.45

    # Liveness mode: "not_implemented" (honest placeholder until anti-spoofing model is added)
    liveness_mode: str = "not_implemented"

    def allowed_mime_set(self) -> set[str]:
        return {m.strip().lower() for m in self.allowed_mime_types.split(",") if m.strip()}


@lru_cache
def get_settings() -> Settings:
    return Settings()
