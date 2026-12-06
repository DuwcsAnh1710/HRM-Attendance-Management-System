# 12 – Báo Cáo Xác Minh Live ONNX, E2E & Liveness (M5.2.1)

## 1. ONNX Model Evaluation & Checksum (`TESTED / PASS`)
Đã tải 2 file weights chính thức từ `github.com/opencv/opencv_zoo` vào `face-service/models/` (gitignored):

| File | Nguồn | License Weights | Dung lượng | SHA-256 |
|---|---|---|---|---|
| `face_detection_yunet_2023mar.onnx` | `opencv/opencv_zoo` | **MIT License** | 232,589 bytes | `8F2383E4DD3CFBB4553EA8718107FC0423210DC964F9F4280604804ED2552FA4` |
| `face_recognition_sface_2021dec.onnx` | `opencv/opencv_zoo` | **Apache-2.0 License** | 38,696,353 bytes | `0BA9FBFA01B5270C96627C4EF784DA859931E02F04419C829E83484087C34E79` |

---

## 2. Live Inference & Full-Pipeline CPU Benchmark (`TESTED / PASS`)
- **Môi trường:** `Intel64 Family 6 Model 140 Stepping 1, GenuineIntel (8 cores)`, Python `3.11.9`, OpenCV `4.10.0.84` (CPUExecutionProvider), ảnh test `face_a.jpg` (`320x320`–`512x512`, không commit vào repo).
- **Model Load Time:** `91.68 ms`
- **Detection (`YuNet`):** `14.29 ms` trung bình
- **Quality Gate:** `0.87 ms` trung bình
- **Alignment + Embedding (`SFace` 128-dim):** `14.84 ms` trung bình
- **Cosine Matching:** `0.1704 ms` trung bình
- **Full Pipeline End-to-End (Decode + Detect + Quality + Embed + Match):**
  - **P50:** `32.52 ms`
  - **P95:** `45.59 ms`
- **Traced Peak Python Heap:** `3.82 MB`

---

## 3. FAR / FRR / ROC (`NEEDS_VALIDATION`)
- Chưa có tập dữ liệu đa cá thể hợp lệ (multi-subject dataset có consent/license) trong repository để đo FAR, FRR, ROC và TAR@FAR mục tiêu.
- Ngưỡng `FACE_MATCH_THRESHOLD=0.363` (`sface-cosine-v1`) chỉ là giá trị khởi tạo tham khảo theo tài liệu OpenCV SFace; **bắt buộc** hiệu chỉnh bằng dữ liệu thực nghiệm trước khi vận hành Production.

---

## 4. Live E2E Test Results (`TESTED / PASS`)
Chạy [LiveM52E2ETest.java](file:///d:/duanquanli/HRM-Attendance-Management-System/hrms-api/src/test/java/com/example/hrms/LiveM52E2ETest.java) kết nối trực tiếp Spring Boot ↔ Python Face Service thật (`127.0.0.1:8001` chạy `YuNet + SFace`) ↔ PostgreSQL (`hrms_test_db`):
- `GET /api/mobile/bootstrap`: `faceServiceAvailable = true` (**PASS**)
- `POST /api/biometric/consent` + `POST /api/biometric/enroll-image`: gọi Python (`77.95 ms`), mã hóa AES-256-GCM và lưu `540 bytes` ciphertext vào PostgreSQL (**PASS**)
- `POST /api/attendance/check-in` (`require_face = true`, `faceImageBase64` + HQ GPS): gọi Python `/internal/v1/face/verify` (`45.57 ms`, `matched = True`), `resultStatus = SUCCESS`, `gpsStatus = PASSED` (**PASS**)
- Idempotency (`clientRequestId` replay): trả về cùng `attemptId` (**PASS**)
- `DELETE /api/biometric/consent`: từ chối punch tiếp theo với `1042` (`BIOMETRIC_CONSENT_REQUIRED`) (**PASS**)
- `PATCH /employees/{id}/status?status=INACTIVE`: từ chối JWT hiện tại với `401` (**PASS**)
- Python hoàn toàn stateless, không kết nối PostgreSQL, không ghi ảnh/embedding vào log.

---

## 5. Liveness Evaluation (`NOT_IMPLEMENTED`)
- Giữ nguyên `HonestPlaceholderLivenessDetector` (`LIVENESS_MODE=not_implemented`): khi `require_liveness=true` trả `NOT_IMPLEMENTED` (`passed=false`), **không giả lập thành công**.
- Đánh giá hướng triển khai:
  - **Passive Liveness (ví dụ MiniFASNet ONNX):** Tiện lợi nhất cho Mobile (chụp 1 ảnh), cần model ONNX có license thương mại rõ ràng và benchmark trên print/replay attacks.
  - **Active Challenge-Response (nháy mắt, quay đầu):** Giảm tấn công ảnh tĩnh, tăng thời gian thao tác trên Mobile.
  - **Presentation / Replay Attack Detection:** Cần thu thập/kiểm thử thực tế trước khi bật `require_liveness = true`.

---

## 6. Trạng thái tổng thể & Remaining Issues
- **IMPLEMENTED & TESTED / PASS:** Python Service (`7/7 pytest`), Spring Boot (`52/52 mvnw test`), Live E2E (`1/1 LiveM52E2ETest`), Full CPU Benchmark.
- **NEEDS_VALIDATION:** Hiệu chỉnh `FACE_MATCH_THRESHOLD` (FAR/FRR/ROC) trên tập dữ liệu đa cá thể hợp lệ; kiểm thử `docker compose up --build` trên môi trường server đích.
- **NOT_IMPLEMENTED:** Liveness Anti-Spoofing model (chưa kích hoạt `require_liveness=true`).
