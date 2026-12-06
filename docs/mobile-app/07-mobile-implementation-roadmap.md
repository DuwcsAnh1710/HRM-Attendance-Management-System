# 07 – Kế Hoạch Triển Khai Mobile App (Implementation Roadmap)

## 1. Phân loại mức độ sẵn sàng của các chức năng

| Nhóm | Chức năng | Ghi chú kỹ thuật |
|---|---|---|
| **Triển khai ngay với Backend hiện tại** | Login, Logout, Change Password, Employee Dashboard (`/dashboards/me`), My Schedule (`/me/schedule`), Attendance Status/History/Attempts, Attendance Adjustments (tạo & xem), Leave Types/Balances/Requests/Cancel, Biometric Consent & Profile Status | Các API đã hoạt động và có integration tests pass. |
| **Cần điều chỉnh Backend (không phụ thuộc M5.2)** | Sửa bug đơn vị `app.jwt.expiration` (ms vs s); kiểm tra `employees.status == 'ACTIVE'` trong `jwtDecoder` & `AttendanceService`; thêm `GET /api/mobile/bootstrap`; thêm `POST /api/auth/refresh` (nếu áp dụng token ngắn hạn) | Cần làm trước hoặc song song với Phase 2–3 của Flutter. |
| **Cần thay đổi Database (nếu áp dụng Eligibility tường minh)** | Thêm cột/bảng xác định `attendance_required` / `is_attendance_exempt` (hoặc gán policy theo nhân viên/phòng ban) | Chỉ thực hiện bằng Flyway migration mới (`V9__...`), **không** sửa `V1`–`V8` đã áp dụng. |
| **Phụ thuộc M5.2 (Python Face Service)** | Face Enrollment từ ảnh camera, Face Verification khi Check-in/Check-out, Liveness Detection | Hiện `FaceVerificationPlaceholder` trả `NOT_IMPLEMENTED`. Cần Python Service + cập nhật `BiometricController`/`AttendanceController` nhận ảnh. |
| **Chưa cần triển khai ở MVP** | Push Notification, Offline Check-in queue, Device Binding UI (`DeviceController`), duyệt đơn trên Mobile | Đưa vào giai đoạn sau hoặc giữ trên Web HRMS. |

---

## 2. Kế hoạch triển khai theo Phase

| Phase | Tên Phase | Công việc chính | Phụ thuộc | Deliverables | Acceptance Criteria (Tiêu chí nghiệm thu) |
|---|---|---|---|---|---|
| **Phase 0** | **Backend Audit** | Audit M1–M7, kiểm tra Security, DB, Tests, lập API Matrix | Không | Bộ tài liệu `docs/mobile-app/01` đến `08` | 100% endpoint được kiểm chứng từ source code, 43 tests hiện có vẫn pass. |
| **Phase 1** | **Mobile Requirements & Design + Backend Prep** | Chốt User Scope, Screen List, UI/UX wireframe; sửa bug `jwt.expiration`, kiểm tra `ACTIVE` status, triển khai `/api/mobile/bootstrap` | Phase 0 | Wireframe 12 màn hình; PR Backend Prep + unit/integration tests | Bootstrap trả đủ Profile, Eligibility, Policy, BiometricStatus; toàn bộ test Backend pass. |
| **Phase 2** | **Flutter Foundation** | Khởi tạo project Flutter, cấu hình Android/iOS permissions, Dio + AuthInterceptor, `flutter_secure_storage`, `go_router`, Riverpod, Error mapper | Phase 1 | App skeleton chạy được trên Android & iOS; màn hình Splash & Login | Đăng nhập thật vào `hrms-api`, lưu token vào Keystore/Keychain, tự điều hướng khi `401`. |
| **Phase 3** | **Core Employee Features** | Dashboard (`/dashboards/me`), Profile & Change Password, Shift Schedule (`/me/schedule`), Attendance History & Adjustments, Leave Balance & Leave Request | Phase 2 | 7 màn hình core nhân viên hoạt động end-to-end | Nhân viên xem được công, ca, gửi/hủy đơn nghỉ phép và chỉnh công; không có nút duyệt. |
| **Phase 4** | **Attendance GPS Integration** | Tích hợp `geolocator`, `permission_handler`, `clientRequestId` (UUID), màn hình Check-in/out theo Attendance Policy (`require_gps`) | Phase 3 | Luồng Check-in/Check-out GPS hoàn chỉnh | Chấm công thành công trong geofence; báo đúng lỗi khi ngoài geofence, GPS yếu hoặc double-submit. |
| **Phase 5** | **Biometric & M5.2 Integration** | Tích hợp `camera`, màn hình Consent & Face Enrollment, kết nối Spring Boot ↔ Python Face Service (M5.2) cho Liveness + 1:1 Face Matching | Phase 4 + **M5.2 Python Face Service** | Luồng Enrollment & Face+GPS Check-in/out hoàn chỉnh | Enroll từ ảnh camera thật, mã hóa AES-256-GCM; Check-in/out kiểm tra Liveness + Face Match thật, xử lý đủ 11 error cases. |
| **Phase 6** | **Testing & Deployment** | Test thiết bị thật Android/iOS, Integration & Security testing, kiểm tra hiệu năng camera/GPS, build release (AAB/IPA) & tài liệu deploy | Phase 5 | Test report, Release builds, Deployment Guide | 100% test cases trong `08-mobile-test-plan.md` đạt Pass; không lộ token/ảnh nhạy cảm. |

---

## 3. Đề xuất MVP khả thi & Lộ trình tiếp theo

- **MVP Giai đoạn 1 (Có thể hoàn thành ngay sau Phase 1–4, không bị block bởi M5.2):**
  - Login/Logout/Change Password + Bootstrap.
  - Dashboard, Shift Schedule, Attendance History, Leave Balance/Request, Attendance Adjustment Request.
  - Check-in/Check-out bằng **GPS + Geofence** (sử dụng policy `require_gps = true, require_face = false` như `POL_DEFAULT` hiện tại).
- **MVP Hoàn chỉnh (Phase 5 – sau khi M5.2 Python Face Service sẵn sàng):**
  - Bật `require_face = true, require_liveness = true`.
  - Hoàn thiện Face Enrollment & Face Verification qua ảnh từ Camera trước.
- **Giai đoạn sau (Post-MVP):**
  - Refresh Token Rotation, Push Notification nhắc chấm công / thông báo kết quả duyệt đơn, Device Binding (`DEVICE_WRITE`).
