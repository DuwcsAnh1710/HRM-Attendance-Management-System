# 09 – Kế Hoạch & Kết Quả Kiểm Thử (Test Plan & Results)

> **Quy tắc:** Chỉ đánh dấu **PASS** cho các test đã thực sự chạy và đạt kết quả.

## 1. Kết quả kiểm thử đã chạy thực tế

| Nhóm | Bộ test | Số lượng | Kết quả | Ghi chú |
|---|---|---|---|---|
| **Python Face Service** | `pytest -v` (`face-service/tests/test_face_service.py`) | 6 test functions (bao gồm health, model info, auth key, invalid/large image, 0/multi/low-quality faces, match/mismatch, dimension/model mismatch, liveness `NOT_IMPLEMENTED`) | **6/6 PASS** (`7.65s`) | Dùng `FakeUnitTestFaceProvider` (đánh dấu rõ là unit test). |
| **Spring Boot M1–M7 + M5.2** | `mvnw test` (`hrms-api`) | **52/52 PASS** (`0 Failures, 0 Errors`, `01:46 min`) | **52/52 PASS** | Bao gồm 47 tests M1–M7 + Mobile Prep + 5 tests mới trong `PythonFaceVerificationServiceTest` (mock `PythonFaceServiceClient`). |

## 2. Các hạng mục cần kiểm thử tiếp (`NEEDS_VALIDATION`)
- **Live ONNX Weights & E2E Spring Boot ↔ Python:** Cần tải 2 file weights chính thức (`face_detection_yunet_2023mar.onnx`, `face_recognition_sface_2021dec.onnx`) vào `face-service/models/` và chạy kiểm thử end-to-end với ảnh khuôn mặt thử nghiệm hợp pháp (không dùng dữ liệu thật nhân viên khi chưa có consent).
- **Docker Compose Integration:** Build và chạy `docker compose up --build` trên mạng `hrms_internal`.
- **Hiệu chuẩn ngưỡng (`FACE_MATCH_THRESHOLD`):** Đo FAR / FRR / ROC trên tập ảnh đại diện trước khi chốt ngưỡng Production.
