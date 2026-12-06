# 03 – Kiến Trúc Python Face Service (`face-service/`)

## 1. Cấu trúc thư mục thực tế

```text
face-service/
  app/
    api/routes/
      health.py        # GET /internal/v1/health, GET /internal/v1/model/info
      face.py          # POST /internal/v1/face/enroll, POST /internal/v1/face/verify
    core/
      config.py        # Pydantic Settings từ env
      logging.py       # Logger không ghi ảnh/embedding/API key
      security.py      # X-API-Key (hmac.compare_digest) + rate limiter
    providers/
      base.py          # FaceModelProvider ABC, DetectedFace, ModelMetadata
      selected_provider.py # OpenCVSFaceProvider (YuNet + SFace CPU)
    schemas/
      common.py        # HealthResponse, ModelInfoResponse, ErrorDetail
      face.py          # QualityResult, LivenessResult, EnrollResponse, VerifyRequest/Response
    services/
      face_detector.py
      face_quality.py  # Multi-signal quality gate (count, size, blur, brightness, pose)
      face_liveness.py # FaceLivenessDetector + HonestPlaceholderLivenessDetector
      face_embedding.py# L2 normalization
      face_matcher.py  # Cosine similarity + dimension/NaN/model_version checks
    utils/
      image_processing.py # MIME, max size, Pillow decompression-bomb guard, EXIF transpose
    main.py            # FastAPI app (docs/openapi disabled, lifespan model load)
  models/              # Thư mục chứa file .onnx (không commit weights lên Git)
  tests/
    test_face_service.py
  Dockerfile
  requirements.txt
  .env.example
  README.md
```

## 2. Nguyên tắc thiết kế
- **Stateless & Không DB:** Python Service không kết nối PostgreSQL, không lưu ảnh xuống đĩa, giải phóng `raw_bytes`, `bgr_image`, `probe_embedding` trong `finally`.
- **Không lộ Swagger ra ngoài:** Tắt `docs_url`, `redoc_url`, `openapi_url` ở FastAPI vì đây là service nội bộ.
- **Provider Abstraction:** Tách biệt hoàn toàn `FaceModelProvider` để dễ nâng cấp model trong tương lai.
