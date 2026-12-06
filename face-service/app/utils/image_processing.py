import base64
import io
import numpy as np
from PIL import Image, ImageOps, UnidentifiedImageError

from app.core.config import get_settings


class ImageValidationError(Exception):
    def __init__(self, error_code: str, message: str):
        super().__init__(message)
        self.error_code = error_code
        self.message = message


def decode_and_validate_image(raw_bytes: bytes, mime_type: str | None) -> np.ndarray:
    """
    Validates MIME type, byte size, pixel count (decompression-bomb guard),
    applies EXIF orientation, and returns a BGR numpy array in memory.
    Never writes images to disk.
    """
    settings = get_settings()

    if not raw_bytes:
        raise ImageValidationError("INVALID_IMAGE", "Empty image payload")

    if len(raw_bytes) > settings.max_image_bytes:
        raise ImageValidationError(
            "IMAGE_TOO_LARGE",
            f"Image exceeds max size of {settings.max_image_bytes} bytes",
        )

    normalized_mime = (mime_type or "").split(";")[0].strip().lower()
    if normalized_mime not in settings.allowed_mime_set():
        raise ImageValidationError(
            "INVALID_IMAGE",
            f"Unsupported MIME type: {normalized_mime or 'unknown'}",
        )

    Image.MAX_IMAGE_PIXELS = settings.max_image_pixels
    try:
        with Image.open(io.BytesIO(raw_bytes)) as img:
            img.verify()
        with Image.open(io.BytesIO(raw_bytes)) as img:
            if img.format not in {"JPEG", "PNG"}:
                raise ImageValidationError("INVALID_IMAGE", f"Unsupported image format: {img.format}")
            oriented = ImageOps.exif_transpose(img).convert("RGB")
            rgb = np.asarray(oriented, dtype=np.uint8)
            # RGB -> BGR for OpenCV
            bgr = rgb[:, :, ::-1].copy()
            return bgr
    except ImageValidationError:
        raise
    except (UnidentifiedImageError, Image.DecompressionBombError, OSError, ValueError) as exc:
        raise ImageValidationError("INVALID_IMAGE", f"Malformed or unsafe image: {type(exc).__name__}") from exc


def decode_base64_image(b64_data: str, mime_type: str | None) -> np.ndarray:
    try:
        raw = base64.b64decode(b64_data, validate=True)
    except Exception as exc:
        raise ImageValidationError("INVALID_IMAGE", "Invalid base64 image encoding") from exc
    return decode_and_validate_image(raw, mime_type)
