import base64
import io
import os
import numpy as np
from fastapi.testclient import TestClient
from PIL import Image
import pytest

from app.core.config import get_settings
from app.main import app
from app.providers.base import DetectedFace, FaceModelProvider, ModelMetadata
from app.providers.selected_provider import set_face_provider


class FakeUnitTestFaceProvider(FaceModelProvider):
    """
    UNIT-TEST-ONLY deterministic provider. Never used in production.
    Uses image pixel markers to simulate 0 faces, >1 faces, small face, or valid face.
    """

    def __init__(self, loaded: bool = True, vector_seed: float = 1.0):
        self._loaded = loaded
        self._vector_seed = vector_seed

    def load(self) -> None:
        self._loaded = True

    def is_loaded(self) -> bool:
        return self._loaded

    def metadata(self) -> ModelMetadata:
        return ModelMetadata(
            provider="fake_unit_test",
            model_name="YuNet+SFace",
            model_version="sface-2021dec",
            embedding_dimension=128,
            preprocessing_version="yunet-align-v1",
            runtime_provider="CPUExecutionProvider",
            model_license_reference="UNIT_TEST_ONLY",
        )

    def detect_faces(self, bgr_image: np.ndarray) -> list[DetectedFace]:
        # Encode test scenario in top-left pixel R channel (BGR index 2)
        marker = int(bgr_image[0, 0, 2])
        if marker == 10:  # no face
            return []
        landmarks = np.array(
            [[140, 120], [180, 120], [160, 145], [145, 175], [175, 175]],
            dtype=np.float32,
        )
        face1 = DetectedFace(
            bbox=(100, 80, 120, 140),
            confidence=0.99,
            landmarks=landmarks,
            raw_detection=np.zeros(15, dtype=np.float32),
        )
        if marker == 20:  # multiple faces
            return [face1, face1]
        if marker == 30:  # too small
            return [
                DetectedFace(
                    bbox=(100, 80, 30, 35),
                    confidence=0.99,
                    landmarks=landmarks,
                    raw_detection=np.zeros(15, dtype=np.float32),
                )
            ]
        return [face1]

    def extract_embedding(self, bgr_image: np.ndarray, face: DetectedFace) -> np.ndarray:
        # Use pixel [0, 1, 2] to control embedding direction for match/mismatch tests
        direction = int(bgr_image[0, 1, 2])
        vec = np.zeros(128, dtype=np.float32)
        if direction == 99:
            vec[1] = 1.0  # orthogonal -> cosine similarity = 0.0
        else:
            vec[0] = self._vector_seed
        return vec


def make_test_jpeg(
    width: int = 320,
    height: int = 320,
    marker_r: int = 0,
    dir_r: int = 0,
    dark: bool = False,
    blurry: bool = False,
) -> bytes:
    if dark:
        arr = np.full((height, width, 3), 10, dtype=np.uint8)
    elif blurry:
        arr = np.full((height, width, 3), 128, dtype=np.uint8)
    else:
        # High-frequency checkerboard pattern for sharp Laplacian score
        yy, xx = np.indices((height, width))
        pattern = ((xx // 4 + yy // 4) % 2) * 160 + 40
        arr = np.stack([pattern, pattern, pattern], axis=-1).astype(np.uint8)
    arr[0, 0, 0] = marker_r
    arr[0, 1, 0] = dir_r
    buf = io.BytesIO()
    Image.fromarray(arr, mode="RGB").save(buf, format="PNG")
    return buf.getvalue()


@pytest.fixture(autouse=True)
def setup_env_and_provider():
    os.environ["FACE_API_KEY"] = "test-internal-key"
    get_settings.cache_clear()
    set_face_provider(FakeUnitTestFaceProvider(loaded=True))
    yield
    set_face_provider(None)
    get_settings.cache_clear()


client = TestClient(app)
HEADERS = {"X-API-Key": "test-internal-key"}


def test_health_and_model_info():
    r = client.get("/internal/v1/health")
    assert r.status_code == 200
    assert r.json()["status"] == "UP"
    assert r.json()["model_loaded"] is True

    m = client.get("/internal/v1/model/info", headers=HEADERS)
    assert m.status_code == 200
    assert m.json()["embedding_dimension"] == 128
    assert m.json()["model_version"] == "sface-2021dec"


def test_auth_rejects_missing_or_query_api_key():
    assert client.get("/internal/v1/model/info").status_code == 401
    assert client.get("/internal/v1/model/info?api_key=test-internal-key").status_code == 401
    assert client.get("/internal/v1/model/info", headers={"X-API-Key": "wrong"}).status_code == 401


def test_invalid_image_and_too_large():
    r = client.post(
        "/internal/v1/face/enroll",
        headers=HEADERS,
        files={"image": ("bad.png", b"not-an-image", "image/png")},
    )
    assert r.status_code == 400
    assert r.json()["detail"]["error_code"] == "INVALID_IMAGE"

    too_big = b"x" * (5 * 1024 * 1024 + 10)
    r2 = client.post(
        "/internal/v1/face/enroll",
        headers=HEADERS,
        files={"image": ("big.png", too_big, "image/png")},
    )
    assert r2.status_code == 413
    assert r2.json()["detail"]["error_code"] == "IMAGE_TOO_LARGE"


def test_enroll_no_face_multiple_faces_low_quality():
    # No face
    r0 = client.post(
        "/internal/v1/face/enroll",
        headers=HEADERS,
        files={"image": ("nof.png", make_test_jpeg(marker_r=10), "image/png")},
    )
    assert r0.status_code == 200
    assert r0.json()["success"] is False
    assert r0.json()["failure_reason"] == "FACE_NOT_DETECTED"

    # Multiple faces
    r2 = client.post(
        "/internal/v1/face/enroll",
        headers=HEADERS,
        files={"image": ("multi.png", make_test_jpeg(marker_r=20), "image/png")},
    )
    assert r2.json()["failure_reason"] == "MULTIPLE_FACES"

    # Too small
    r_small = client.post(
        "/internal/v1/face/enroll",
        headers=HEADERS,
        files={"image": ("small.png", make_test_jpeg(marker_r=30), "image/png")},
    )
    assert r_small.json()["failure_reason"] == "FACE_QUALITY_FAILED"

    # Blurry / flat
    r_blur = client.post(
        "/internal/v1/face/enroll",
        headers=HEADERS,
        files={"image": ("blur.png", make_test_jpeg(blurry=True), "image/png")},
    )
    assert r_blur.json()["failure_reason"] == "FACE_QUALITY_FAILED"

    # Dark
    r_dark = client.post(
        "/internal/v1/face/enroll",
        headers=HEADERS,
        files={"image": ("dark.png", make_test_jpeg(dark=True), "image/png")},
    )
    assert r_dark.json()["failure_reason"] == "FACE_QUALITY_FAILED"


def test_enroll_success_and_verify_match_mismatch():
    img_bytes = make_test_jpeg()
    enroll = client.post(
        "/internal/v1/face/enroll",
        headers=HEADERS,
        files={"image": ("ok.png", img_bytes, "image/png")},
        data={"request_id": "req-1"},
    )
    assert enroll.status_code == 200
    body = enroll.json()
    assert body["success"] is True
    assert body["embedding_dimension"] == 128
    emb = body["embedding"]

    # Match
    v_match = client.post(
        "/internal/v1/face/verify",
        headers=HEADERS,
        json={
            "probe_image_base64": base64.b64encode(img_bytes).decode(),
            "probe_mime_type": "image/png",
            "reference_embedding": emb,
            "expected_model_version": "sface-2021dec",
            "require_liveness": False,
            "request_id": "req-2",
        },
    )
    assert v_match.status_code == 200
    assert v_match.json()["match_result"] is True
    assert v_match.json()["similarity_score"] == pytest.approx(1.0, abs=1e-4)

    # Mismatch
    diff_bytes = make_test_jpeg(dir_r=99)
    v_miss = client.post(
        "/internal/v1/face/verify",
        headers=HEADERS,
        json={
            "probe_image_base64": base64.b64encode(diff_bytes).decode(),
            "probe_mime_type": "image/png",
            "reference_embedding": emb,
            "expected_model_version": "sface-2021dec",
            "require_liveness": False,
        },
    )
    assert v_miss.status_code == 200
    assert v_miss.json()["match_result"] is False
    assert v_miss.json()["failure_reason"] == "FACE_MISMATCH"


def test_verify_dimension_mismatch_model_mismatch_and_liveness_not_implemented():
    img_b64 = base64.b64encode(make_test_jpeg()).decode()

    # Dimension mismatch
    r_dim = client.post(
        "/internal/v1/face/verify",
        headers=HEADERS,
        json={
            "probe_image_base64": img_b64,
            "probe_mime_type": "image/png",
            "reference_embedding": [0.1, 0.2],
            "expected_model_version": "sface-2021dec",
        },
    )
    assert r_dim.status_code == 400
    assert r_dim.json()["detail"]["error_code"] == "EMBEDDING_INVALID"

    # Model version mismatch
    r_mod = client.post(
        "/internal/v1/face/verify",
        headers=HEADERS,
        json={
            "probe_image_base64": img_b64,
            "probe_mime_type": "image/png",
            "reference_embedding": [1.0] + [0.0] * 127,
            "expected_model_version": "old-model-v0",
        },
    )
    assert r_mod.status_code == 400
    assert r_mod.json()["detail"]["error_code"] == "MODEL_VERSION_MISMATCH"

    # Liveness required -> honest NOT_IMPLEMENTED (never faked)
    r_live = client.post(
        "/internal/v1/face/verify",
        headers=HEADERS,
        json={
            "probe_image_base64": img_b64,
            "probe_mime_type": "image/png",
            "reference_embedding": [1.0] + [0.0] * 127,
            "expected_model_version": "sface-2021dec",
            "require_liveness": True,
        },
    )
    assert r_live.status_code == 200
    assert r_live.json()["liveness_passed"] is False
    assert r_live.json()["liveness_status"] == "NOT_IMPLEMENTED"
    assert r_live.json()["match_result"] is False
    assert r_live.json()["failure_reason"] == "LIVENESS_NOT_IMPLEMENTED"
