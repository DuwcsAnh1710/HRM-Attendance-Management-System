# 04 – API Contract (Python Face Service Internal API)

Tất cả endpoint dưới tiền tố `/internal/v1`, chỉ truy cập qua mạng nội bộ Docker (`hrms_internal`).
Các endpoint `/model/info` và `/face/*` bắt buộc header `X-API-Key: <FACE_API_KEY>` (từ chối nếu truyền qua query parameter).

---

## 1. `GET /internal/v1/health`
- **Mục đích:** Container healthcheck & kiểm tra trạng thái sẵn sàng của model.
- **Response (`200 OK`):**
```json
{
  "status": "UP",
  "model_loaded": true,
  "model_version": "sface-2021dec",
  "device_type": "CPU",
  "service_version": "1.0.0"
}
```
*(Nếu chưa có file `.onnx` trong `models/`, `status` là `"DEGRADED"` và `model_loaded` là `false`.)*

## 2. `GET /internal/v1/model/info`
- **Auth:** `X-API-Key`
- **Response (`200 OK`):** `provider`, `model_name`, `model_version`, `embedding_dimension`, `preprocessing_version`, `runtime_provider`, `model_license_reference`.

## 3. `POST /internal/v1/face/enroll`
- **Auth:** `X-API-Key`
- **Request:** `multipart/form-data` (`image`: JPEG/PNG <= 5MB, `request_id`: optional, `require_liveness`: bool default `false`).
- **Response (`200 OK`):** `success`, `embedding` (128 floats L2-normalized), `embedding_dimension`, `model_name`, `model_version`, `preprocessing_version`, `quality_result`, `liveness_result`, `processing_time_ms`, `failure_reason`.

## 4. `POST /internal/v1/face/verify`
- **Auth:** `X-API-Key`
- **Request (`application/json`):** `probe_image_base64`, `probe_mime_type`, `reference_embedding`, `expected_model_version`, `require_liveness`, `request_id`.
- **Response (`200 OK`):** `face_detected`, `quality_passed`, `liveness_passed`, `liveness_status`, `match_result`, `similarity_score`, `threshold_version`, `model_version`, `processing_time_ms`, `failure_reason`.
*(Không trả embedding mới về Spring Boot trong `/verify`.)*

## 5. Bảng ánh xạ Error Codes (Python → Spring Boot)

| Python `error_code` | HTTP Python | Spring Boot `ErrorCode` |
|---|---|---|
| `INVALID_IMAGE` | `400` | `FACE_IMAGE_INVALID` (`1063`) |
| `IMAGE_TOO_LARGE` | `413` | `FACE_IMAGE_TOO_LARGE` (`1064`) |
| `FACE_NOT_DETECTED` | `200` (`failure_reason`) | `FACE_NOT_DETECTED` (`1065`) |
| `MULTIPLE_FACES` | `200` (`failure_reason`) | `MULTIPLE_FACES` (`1066`) |
| `FACE_QUALITY_FAILED` | `200` (`failure_reason`) | `FACE_QUALITY_FAILED` (`1067`) |
| `LIVENESS_FAILED` | `200` (`failure_reason`) | `LIVENESS_FAILED` (`1068`) |
| `LIVENESS_NOT_IMPLEMENTED` | `200` (`failure_reason`) | `FACE_NOT_IMPLEMENTED` (`1051`) |
| `FACE_MISMATCH` | `200` (`match_result=false`) | `FACE_NO_MATCH` (`1050`) |
| `MODEL_VERSION_MISMATCH` | `400` | `MODEL_VERSION_MISMATCH` (`1069`) |
| `EMBEDDING_INVALID` | `400` | `BIOMETRIC_EMBEDDING_INVALID` (`1046`) |
| `MODEL_NOT_LOADED`, `INVALID_API_KEY` | `503` / `401` | `FACE_SERVICE_UNAVAILABLE` (`1052`) |
