# 05 – Tích Hợp Spring Boot (`hrms-api`)

## 1. Các thành phần đã triển khai
- [PythonFaceServiceConfig.java](file:///d:/duanquanli/HRM-Attendance-Management-System/hrms-api/src/main/java/com/example/hrms/features/biometric/PythonFaceServiceConfig.java): Cấu hình `face-service-url`, `face-service-api-key`, `face-service-timeout-ms` (`5000ms`), tạo `RestClient` có connect/read timeout, không retry vô hạn.
- [PythonFaceServiceClient.java](file:///d:/duanquanli/HRM-Attendance-Management-System/hrms-api/src/main/java/com/example/hrms/features/biometric/PythonFaceServiceClient.java): Gọi `/internal/v1/health`, `/internal/v1/face/enroll`, `/internal/v1/face/verify` với header `X-API-Key` và ánh xạ lỗi về `AppException`.
- [PythonFaceVerificationService.java](file:///d:/duanquanli/HRM-Attendance-Management-System/hrms-api/src/main/java/com/example/hrms/features/biometric/PythonFaceVerificationService.java): Kích hoạt khi `FACE_SERVICE_URL` khác rỗng; giải mã `embedding_ciphertext` (AES-256-GCM) trong bộ nhớ, gửi sang Python và xóa mảng byte/float ngay trong `finally`.
- [FaceVerificationPlaceholder.java](file:///d:/duanquanli/HRM-Attendance-Management-System/hrms-api/src/main/java/com/example/hrms/features/biometric/FaceVerificationPlaceholder.java): Tự động kích hoạt khi `FACE_SERVICE_URL` rỗng, giữ nguyên hành vi trả `NOT_IMPLEMENTED`.

## 2. Luồng Enrollment & Verification
- **Enrollment ảnh (`POST /api/biometric/enroll-image`):** Kiểm tra `ACTIVE` status → Consent `RECORDED` → MIME (`image/jpeg`, `image/png`) & size (`<= 5MB`) → gọi Python → mã hóa AES-256-GCM → lưu `EmployeeBiometricProfile` + `BiometricProfileHistory`. Endpoint cũ `POST /api/biometric/enroll` được giữ nguyên để tương thích ngược.
- **Verification (`POST /api/attendance/check-in` & `/check-out`):** `PunchRequest` hỗ trợ thêm `faceImageBase64` + `faceImageMimeType`. Spring Boot vẫn kiểm tra Employee Status, Shift, Policy, GPS trước/cùng lúc và là nơi quyết định kết quả cuối cùng.
