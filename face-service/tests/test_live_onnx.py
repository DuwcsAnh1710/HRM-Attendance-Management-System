import base64
import io
import os
from pathlib import Path
import numpy as np
from fastapi.testclient import TestClient
from PIL import Image
import pytest

from app.core.config import get_settings
from app.main import app
from app.providers.selected_provider import OpenCVSFaceProvider, set_face_provider

MODELS_DIR = Path(__file__).resolve().parent.parent / "models"
YUNET_PATH = MODELS_DIR / "face_detection_yunet_2023mar.onnx"
SFACE_PATH = MODELS_DIR / "face_recognition_sface_2021dec.onnx"
HAS_WEIGHTS = YUNET_PATH.is_file() and SFACE_PATH.is_file()


def _png_bytes(arr: np.ndarray) -> bytes:
    buf = io.BytesIO()
    Image.fromarray(arr, mode="RGB").save(buf, format="PNG")
    return buf.getvalue()


@pytest.mark.skipif(not HAS_WEIGHTS, reason="Live ONNX weights not present in models/")
def test_live_onnx_provider_loads_and_rejects_non_face_images():
    os.environ["FACE_API_KEY"] = "live-test-key"
    os.environ["MODEL_DIR"] = str(MODELS_DIR)
    get_settings.cache_clear()

    provider = OpenCVSFaceProvider()
    provider.load()
    assert provider.is_loaded() is True
    set_face_provider(provider)

    try:
        client = TestClient(app)
        headers = {"X-API-Key": "live-test-key"}

        # 1. Health reports UP & model_loaded=True
        health = client.get("/internal/v1/health")
        assert health.status_code == 200
        assert health.json()["status"] == "UP"
        assert health.json()["model_loaded"] is True

        # 2. No face (checkerboard) -> FACE_NOT_DETECTED
        yy, xx = np.indices((320, 320))
        checker = (((xx // 8 + yy // 8) % 2) * 180 + 30).astype(np.uint8)
        rgb_checker = np.stack([checker, checker, checker], axis=-1)
        r_no_face = client.post(
            "/internal/v1/face/enroll",
            headers=headers,
            files={"image": ("nof.png", _png_bytes(rgb_checker), "image/png")},
        )
        assert r_no_face.status_code == 200
        assert r_no_face.json()["success"] is False
        assert r_no_face.json()["failure_reason"] == "FACE_NOT_DETECTED"

        # 3. Dark image -> FACE_NOT_DETECTED
        dark = np.full((320, 320, 3), 5, dtype=np.uint8)
        r_dark = client.post(
            "/internal/v1/face/enroll",
            headers=headers,
            files={"image": ("dark.png", _png_bytes(dark), "image/png")},
        )
        assert r_dark.status_code == 200
        assert r_dark.json()["success"] is False
        assert r_dark.json()["failure_reason"] == "FACE_NOT_DETECTED"

        # 4. Overexposed image -> FACE_NOT_DETECTED
        bright = np.full((320, 320, 3), 252, dtype=np.uint8)
        r_bright = client.post(
            "/internal/v1/face/enroll",
            headers=headers,
            files={"image": ("bright.png", _png_bytes(bright), "image/png")},
        )
        assert r_bright.status_code == 200
        assert r_bright.json()["success"] is False
        assert r_bright.json()["failure_reason"] == "FACE_NOT_DETECTED"

        # 5. Model not loaded -> 503 MODEL_NOT_LOADED
        unloaded = OpenCVSFaceProvider()
        set_face_provider(unloaded)
        r_unloaded = client.post(
            "/internal/v1/face/verify",
            headers=headers,
            json={
                "probe_image_base64": base64.b64encode(_png_bytes(rgb_checker)).decode(),
                "probe_mime_type": "image/png",
                "reference_embedding": [1.0] + [0.0] * 127,
                "expected_model_version": "sface-2021dec",
            },
        )
        assert r_unloaded.status_code == 503
        assert r_unloaded.json()["detail"]["error_code"] == "MODEL_NOT_LOADED"
    finally:
        set_face_provider(None)
        get_settings.cache_clear()
