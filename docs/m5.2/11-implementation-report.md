# 11 – Báo Cáo Tổng Kết Triển Khai M5.2 (Implementation Report)

## 1. Trạng thái từng hạng mục

| Hạng mục | Trạng thái | Chi tiết |
|---|---|---|
| Audit Backend M5.1 | **TESTED / DONE** | Đã kiểm tra toàn bộ M5.1, `BiometricCryptoService` (AES-256-GCM), `CheckinAttempt` idempotency, Consent gate (`01-m51-backend-audit.md`). |
| Đánh giá Model & License | **DONE** | Chọn `OpenCV YuNet (MIT) + SFace (Apache-2.0)` cho phép dùng thương mại (`02-face-model-evaluation.md`). |
| Python FastAPI Service (`face-service/`) | **IMPLEMENTED & UNIT-TESTED** | Đã xây dựng đầy đủ `/health`, `/model/info`, `/face/enroll`, `/face/verify`, quality gate, cosine matcher, API key auth, decompression-bomb guard; **6/6 pytest pass**. |
| Spring Boot Integration (`hrms-api`) | **IMPLEMENTED & UNIT-TESTED** | Đã thêm `PythonFaceServiceConfig`, `PythonFaceServiceClient`, `PythonFaceVerificationService`, `/biometric/enroll-image`, `PunchRequest.faceImageBase64`, ánh xạ `ErrorCode 1063–1069`; **52/52 Maven tests pass**. |
| Docker & Internal Network | **IMPLEMENTED** | Đã tạo `face-service/Dockerfile` (non-root, healthcheck) và `docker-compose.yml` (`hrms_internal`, `expose: 8001` không public port). |
| Live ONNX Weights & E2E Docker | **NEEDS_VALIDATION** | Cần tải 2 file `.onnx` chính thức từ `opencv/opencv_zoo` vào `face-service/models/` để chạy inference thật và đo benchmark end-to-end. |
| Liveness Anti-Spoofing Model | **NOT_IMPLEMENTED** | `HonestPlaceholderLivenessDetector` trả `NOT_IMPLEMENTED` khi `require_liveness=true`; **không** giả lập thành công. |
| Threshold Calibration (FAR/FRR/ROC) | **NEEDS_VALIDATION** | Cần tập dữ liệu kiểm thử đại diện (có cơ sở pháp lý/consent) để hiệu chỉnh `FACE_MATCH_THRESHOLD` trước Production. |

## 2. Thay đổi Database
- Không tạo thêm migration mới (`V1`–`V8` giữ nguyên; không sửa migration cũ, không DROP/TRUNCATE).
- `employee_biometric_profiles` hiện đã lưu `model_version`, `embedding_dimension`, `encryption_key_version`, `status`.

## 3. Hướng nâng cấp tiếp theo
1. Tải `face_detection_yunet_2023mar.onnx` và `face_recognition_sface_2021dec.onnx` từ `opencv/opencv_zoo` vào `face-service/models/` và chạy E2E với `docker compose up --build`.
2. Bật `FACE_SERVICE_URL=http://localhost:8001` (hoặc `http://face-service:8001`) + `FACE_API_KEY` ở Spring Boot để `GET /api/mobile/bootstrap` tự động báo `faceServiceAvailable = true`, mở khóa luồng chụp đăng ký & xác thực khuôn mặt trên Flutter App (`hrms_mobile`).
3. Tích hợp mô hình Anti-Spoofing ONNX đã xác minh license vào `FaceLivenessDetector` để kích hoạt `require_liveness = true`.
