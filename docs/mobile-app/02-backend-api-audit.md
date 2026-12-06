# 02 – Kiểm Toán Toàn Bộ Backend API (M1 – M7 Audit)

Tài liệu này tổng hợp kết quả kiểm tra trực tiếp source code `hrms-api` (Controller, Service, Repository, Entity, DTO, `SecurityConfig`, `GlobalExceptionHandler`, `ErrorCode`, Flyway migrations `V1`–`V8`, và 10 test suites với 43 automated tests).

> **Quy ước đường dẫn gốc:** `application.properties` cấu hình `server.servlet.context-path=/api`, nên mọi endpoint thực tế đều có tiền tố `/api`.

---

## 1. Nhận định chung về kiến trúc & bảo mật hiện tại

1. **Authentication & JWT (`SecurityConfig.java`, `AuthenticationService.java`):**
   - Sử dụng JWT ký `HS512` (Nimbus JOSE). Subject (`sub`) là `employeeId` (UUID), claim `scope` chứa danh sách `permission_code`, claim `roles` chứa `role_code`.
   - Đã có cơ chế logout blacklist qua bảng `invalidated_tokens` (`jti`) và vô hiệu hóa token cũ trước `password_changed_at`.
   - **Phát hiện quan trọng 1 (Bug cấu hình JWT expiration):** `application.properties` khai báo `app.jwt.expiration=${JWT_EXPIRATION:3600000}` (theo mili-giây = 1 giờ), nhưng `AuthenticationService.java` dòng 63–64 đọc `@Value("${app.jwt.expiration:3600}") long expirationSeconds` và cộng theo `ChronoUnit.SECONDS` (dòng 204) → token thực tế sống tới `3,600,000 giây ≈ 41.6 ngày`.
   - **Phát hiện quan trọng 2 (Chưa có Refresh Token):** Chỉ có access token, chưa có refresh token hay rotation.
   - **Phát hiện quan trọng 3 (Kiểm tra trạng thái nhân viên):** `AuthenticationService.authenticate()` kiểm tra `"ACTIVE".equals(employee.getStatus())`, nhưng `SecurityConfig.jwtDecoder` và `AttendanceService.punch()` **không** kiểm tra lại `employees.status == 'ACTIVE'` trên từng request.
2. **RBAC:**
   - `@EnableMethodSecurity` bật `@PreAuthorize("hasAuthority('...')")`.
   - Role `EMPLOYEE` (theo `V4` & `seed_test_rbac_leave.sql`) được cấp: `ATTENDANCE_CHECKIN`, `ATTENDANCE_ADJUST`, `ATTENDANCE_READ`, `LEAVE_REQUEST`, `LEAVE_READ`, `BIOMETRIC_READ`, `BIOMETRIC_WRITE`, `DEVICE_WRITE`.
3. **Biometric & Face Verification (M5.1):**
   - Mã hóa AES-256-GCM (`BiometricCryptoService`) và quản lý consent/profile lifecycle (`BiometricService`) **đã hoạt động** (có unit test & integration test).
   - **Tuy nhiên:** `FaceVerificationPlaceholder` luôn trả về `Status.NOT_IMPLEMENTED`. Đồng thời, cả `POST /api/biometric/enroll` và `POST /api/attendance/check-in|check-out` hiện đang nhận **`embeddingBase64` từ client**, **chưa** nhận ảnh từ Mobile App và **chưa** gọi Python Face Service (M5.2).
4. **Device Management:**
   - Có bảng `registered_devices`, `RegisteredDeviceRepository`, và quyền `DEVICE_READ`/`DEVICE_WRITE`, nhưng **chưa có `DeviceController`**.
5. **Automated Tests:**
   - 43/43 tests (10 test classes) chạy pass ở local (khi set `TZ=Asia/Ho_Chi_Minh`) và đã pass trên GitHub Actions CI (run `47602066099`).

---

## 2. Bảng kết quả API Audit (M1 – M7)

| Module | Chức năng | HTTP Method | API Endpoint | Authentication | Permission | Mobile sử dụng? | Trạng thái | Ghi chú |
|---|---|---|---|---|---|---|---|---|
| **M1** | Đăng nhập | `POST` | `/api/auth/log-in` | Public | PermitAll | Có | `EXISTING_WORKING` | Kiểm tra `employees.email`, BCrypt, `status == ACTIVE`. Cần sửa lỗi đơn vị `app.jwt.expiration` (ms vs s). |
| **M1** | Kiểm tra token | `POST` | `/api/auth/introspect` | Public | PermitAll | Tùy chọn | `EXISTING_WORKING` | Kiểm tra chữ ký, hạn, `invalidated_tokens`, `password_changed_at`. |
| **M1** | Đăng xuất | `POST` | `/api/auth/log-out` | Bearer JWT | Authenticated | Có | `EXISTING_WORKING` | Ghi `jti` vào `invalidated_tokens`. |
| **M1** | Lấy thông tin bản thân | `GET` | `/api/auth/me` | Bearer JWT | Authenticated | Có | `EXISTING_PARTIAL` | Lấy `employeeId` từ JWT `sub`. Thiếu `departmentName`, `positionName`, `attendanceEligible`, `biometricStatus`. |
| **M1** | Đổi mật khẩu | `POST` | `/api/auth/change-password` | Bearer JWT | Authenticated | Có | `EXISTING_WORKING` | Cập nhật `password_changed_at` để vô hiệu hóa token cũ. Thiếu `@Valid` trên `@RequestBody` ở controller. |
| **M1** | Làm mới token | `POST` | `/api/auth/refresh` (dự kiến) | - | - | Có | `MISSING` | Chưa có cơ chế Refresh Token. |
| **M2** | Quản lý nhân viên (CRUD/Search) | `GET/POST/PUT/PATCH` | `/api/employees/**` | Bearer JWT | `EMPLOYEE_READ` / `EMPLOYEE_WRITE` | Không | `EXISTING_WORKING` | Dành cho Web HR/Admin; `EMPLOYEE` không có quyền `EMPLOYEE_READ`. |
| **M2** | Quản lý phòng ban (CRUD) | `GET/POST/PUT/DELETE` | `/api/departments/**` | Bearer JWT | `DEPARTMENT_READ` / `DEPARTMENT_WRITE` | Không | `EXISTING_WORKING` | Dành cho Web HR/Admin. |
| **M2** | Quản lý chức vụ (CRUD) | `GET/POST/PUT/DELETE` | `/api/positions/**` | Bearer JWT | `POSITION_READ` / `POSITION_WRITE` | Không | `EXISTING_WORKING` | Dành cho Web HR/Admin. |
| **M3** | Quản lý ca làm việc (CRUD) | `GET/POST/PUT/DELETE` | `/api/shifts/**` | Bearer JWT | `SHIFT_READ` / `SHIFT_WRITE` | Không | `EXISTING_WORKING` | Dành cho Web HR/Admin. |
| **M3** | Phân ca & xóa phân ca | `POST/GET/DELETE` | `/api/shift-assignments/**` | Bearer JWT | `SHIFT_READ` / `SHIFT_WRITE` | Không | `EXISTING_WORKING` | `GET /shift-assignments?employeeId=` dùng cho Web quản lý. |
| **M3** | Lịch làm việc theo `employeeId` | `GET` | `/api/shift-schedule` | Bearer JWT | `SHIFT_READ` | Không | `EXISTING_WORKING` | Nhận `employeeId` từ query param, dành cho Manager/HR. |
| **M3** | Lịch làm việc của bản thân | `GET` | `/api/me/schedule` | Bearer JWT | `isAuthenticated()` | Có | `EXISTING_WORKING` | Nằm trong `AttendanceController`, lấy `employeeId` từ JWT, trả về lịch theo `from`–`to`. |
| **M4** | Trạng thái chấm công hôm nay | `GET` | `/api/attendance/status` | Bearer JWT | `ATTENDANCE_CHECKIN` | Có | `EXISTING_WORKING` | Trả về ca hôm nay, `nextAction`, `firstCheckIn`, `lastCheckOut`, tên địa điểm & bán kính geofence. |
| **M4** | Check-in | `POST` | `/api/attendance/check-in` | Bearer JWT | `ATTENDANCE_CHECKIN` | Có | `EXISTING_PARTIAL` | GPS, server time, rate limit (1/30s), idempotency (`clientRequestId`) đã chạy. **Thiếu:** nhận ảnh thay cho embedding, kiểm tra `employee.status == ACTIVE`, và Face Verification vẫn là placeholder. |
| **M4** | Check-out | `POST` | `/api/attendance/check-out` | Bearer JWT | `ATTENDANCE_CHECKIN` | Có | `EXISTING_PARTIAL` | Tương tự Check-in. |
| **M4** | Lịch sử các lần thử chấm công | `GET` | `/api/attendance/attempts` | Bearer JWT | `ATTENDANCE_CHECKIN` | Có | `EXISTING_WORKING` | Trả về `List<CheckinAttempt>` của bản thân (có lý do fail như `OUTSIDE_GEOFENCE`, `GPS_ACCURACY_EXCEEDED`). |
| **M4** | Lịch sử chấm công cá nhân | `GET` | `/api/attendance/history` | Bearer JWT | `ATTENDANCE_READ` | Có | `EXISTING_WORKING` | Query `from`, `to` (`LocalDate`), lấy `employeeId` từ JWT. |
| **M4** | Chi tiết bản ghi chấm công | `GET` | `/api/attendance/{id}` | Bearer JWT | `ATTENDANCE_READ` | Có | `EXISTING_WORKING` | Lấy `Attendance` theo ID và xác minh thuộc về `me()`. |
| **M4** | Tạo yêu cầu điều chỉnh công | `POST` | `/api/attendance-adjustments` | Bearer JWT | `ATTENDANCE_ADJUST` | Có | `EXISTING_WORKING` | Nhân viên gửi yêu cầu chỉnh công. |
| **M4** | Xem điều chỉnh công của tôi | `GET` | `/api/attendance-adjustments/my` | Bearer JWT | `ATTENDANCE_ADJUST` | Có | `EXISTING_WORKING` | Danh sách yêu cầu điều chỉnh công của bản thân. |
| **M4** | Duyệt / danh sách chờ điều chỉnh | `POST/GET` | `/api/attendance-adjustments/{id}/decision`, `/pending` | Bearer JWT | `ATTENDANCE_ADJUST_APPROVE` | Không | `EXISTING_WORKING` | Chỉ dùng trên Web HRMS (không đưa lên Mobile). |
| **M5.1** | Ghi nhận Biometric Consent | `POST` | `/api/biometric/consent` | Bearer JWT | `isAuthenticated()` | Có | `EXISTING_WORKING` | Lưu bản ghi `RECORDED` với `policyVersion = 1.0`. |
| **M5.1** | Thu hồi Biometric Consent | `DELETE` | `/api/biometric/consent` | Bearer JWT | `isAuthenticated()` | Có | `EXISTING_WORKING` | Append bản ghi `WITHDRAWN` và tự động revoke profile `ACTIVE` nếu có. |
| **M5.1** | Xem lịch sử Consent | `GET` | `/api/biometric/consent` | Bearer JWT | `isAuthenticated()` | Có | `EXISTING_WORKING` | Trả về `List<ConsentResponse>` theo thứ tự mới nhất. |
| **M5.1** | Đăng ký khuôn mặt (Enroll) | `POST` | `/api/biometric/enroll` | Bearer JWT | `BIOMETRIC_WRITE` | Có | `EXISTING_PARTIAL` | Hiện nhận `embeddingBase64` + `dimension` + `modelVersion` và mã hóa AES-GCM. **Thiếu:** nhận ảnh từ Mobile và gọi Python Face Service trích xuất embedding + liveness/quality. |
| **M5.1** | Xem trạng thái Biometric Profile | `GET` | `/api/biometric/profile` | Bearer JWT | `BIOMETRIC_READ` | Có | `EXISTING_WORKING` | Trả về `ProfileResponse` (không trả ciphertext/embedding). Lưu ý: ném 400 (`BIOMETRIC_PROFILE_NOT_FOUND`) nếu chưa từng enroll. |
| **M5.1** | Thu hồi / xóa dữ liệu Biometric | `POST` | `/api/biometric/profile/{id}/revoke`, `/purge` | Bearer JWT | `BIOMETRIC_WRITE` | Tùy chọn | `EXISTING_WORKING` | Revoke soft-delete; Purge xóa `embeddingCiphertext` sau khi đã revoke. |
| **M5.1** | Xác minh khuôn mặt (`FaceVerificationService`) | Internal | `FaceVerificationPlaceholder` | - | - | - | `EXISTING_PLACEHOLDER` | Luôn trả `NOT_IMPLEMENTED`. Chờ M5.2 Python Face Service. |
| **M5.1** | Đăng ký / quản lý thiết bị | - | - | - | `DEVICE_READ` / `DEVICE_WRITE` | Tùy chọn | `MISSING` | Đã có entity `RegisteredDevice` và repository nhưng chưa có Controller. |
| **M6** | Gửi đơn nghỉ phép | `POST` | `/api/leave-requests` | Bearer JWT | `LEAVE_REQUEST` | Có | `EXISTING_WORKING` | Tự tính `totalDays` theo lịch ca làm việc, kiểm tra trùng ngày, trạng thái `PENDING`. |
| **M6** | Xem lịch sử đơn nghỉ của tôi | `GET` | `/api/leave-requests/my` | Bearer JWT | `LEAVE_READ` | Có | `EXISTING_WORKING` | Trả về `List<LeaveRequestResponse>`. |
| **M6** | Hủy đơn nghỉ phép | `POST` | `/api/leave-requests/{id}/cancel` | Bearer JWT | `LEAVE_REQUEST` | Có | `EXISTING_WORKING` | Hủy đơn `PENDING` hoặc `APPROVED` (tự động ghi ledger `REFUND`). |
| **M6** | Duyệt / danh sách chờ nghỉ phép | `POST/GET` | `/api/leave-requests/{id}/decision`, `/pending` | Bearer JWT | `LEAVE_APPROVE` | Không | `EXISTING_WORKING` | Chỉ dùng trên Web HRMS. |
| **M6** | Xem số dư ngày phép | `GET` | `/api/leave-balances` | Bearer JWT | `LEAVE_READ` | Có | `EXISTING_WORKING` | Query `year` (mặc định năm hiện tại). |
| **M6** | Xem biến động số dư phép | `GET` | `/api/leave-balances/ledger` | Bearer JWT | `LEAVE_READ` | Tùy chọn | `EXISTING_WORKING` | Trả về `List<LeaveBalanceTransaction>`. |
| **M6** | Cấp phát phép năm | `POST` | `/api/leave-balances/allocate` | Bearer JWT | `LEAVE_BALANCE_MANAGE` | Không | `EXISTING_WORKING` | Chỉ dùng trên Web HR. |
| **M6** | Danh sách loại nghỉ phép | `GET` | `/api/leave-types` | Bearer JWT | `LEAVE_READ` | Có | `EXISTING_WORKING` | Trả về các `LeaveType` đang `ACTIVE`. |
| **M7** | Dashboard cá nhân | `GET` | `/api/dashboards/me` | Bearer JWT | `isAuthenticated()` | Có | `EXISTING_WORKING` | Trả về `today`, `totalWorkDays`, `lateCount`, `absentCount`, `totalWorkMinutes`, `pendingLeaveRequests`, `leaveBalances`, `todayShifts`. |
| **M7** | Dashboard Manager / HR | `GET` | `/api/dashboards/manager`, `/hr` | Bearer JWT | `REPORT_VIEW` | Không | `EXISTING_WORKING` | Chỉ dùng trên Web HRMS. |
| **M7** | Swagger / OpenAPI | `GET` | `/api/v3/api-docs/**`, `/api/swagger-ui.html` | Public | PermitAll | Dev only | `EXISTING_WORKING` | Chia 7 nhóm API rõ ràng trong `OpenApiConfig`. |

---

## 3. Phân loại API sau Audit

1. **Dùng trực tiếp cho Mobile App:**
   - `POST /api/auth/log-in`, `POST /api/auth/log-out`, `POST /api/auth/change-password`
   - `GET /api/me/schedule`, `GET /api/attendance/status`, `GET /api/attendance/attempts`, `GET /api/attendance/history`, `GET /api/attendance/{id}`
   - `POST /api/attendance-adjustments`, `GET /api/attendance-adjustments/my`
   - `POST /api/biometric/consent`, `DELETE /api/biometric/consent`, `GET /api/biometric/consent`, `GET /api/biometric/profile`, `POST /api/biometric/profile/{id}/revoke`
   - `POST /api/leave-requests`, `GET /api/leave-requests/my`, `POST /api/leave-requests/{id}/cancel`, `GET /api/leave-balances`, `GET /api/leave-types`
   - `GET /api/dashboards/me`
2. **Cần điều chỉnh cho phù hợp Mobile App:**
   - `GET /api/auth/me`: Bổ sung `departmentName`, `positionName` (hoặc tạo endpoint `/api/mobile/bootstrap`).
   - `POST /api/auth/log-in`: Sửa bug đơn vị `app.jwt.expiration` (ms vs seconds) trong `AuthenticationService.java`.
3. **Cần bổ sung nghiệp vụ (quan trọng trước/trong tích hợp Mobile):**
   - `POST /api/attendance/check-in` & `POST /api/attendance/check-out`: Hỗ trợ nhận ảnh khuôn mặt từ Mobile (thay vì `faceEmbeddingBase64`) khi tích hợp M5.2, bổ sung kiểm tra `employees.status == 'ACTIVE'` và `attendanceEligible`.
   - `POST /api/biometric/enroll`: Hỗ trợ nhận ảnh khuôn mặt từ Mobile và gọi M5.2 trích xuất embedding (thay vì client tự gửi `embeddingBase64`).
   - `FaceVerificationPlaceholder` → Thay thế bằng client gọi Python Face Service (M5.2) có kiểm tra Liveness + Face Matching.
   - `SecurityConfig.jwtDecoder`: Kiểm tra `employees.status == 'ACTIVE'` để chặn token của nhân viên bị khóa/nghỉ việc.
4. **Chưa tồn tại (cần cân nhắc tạo mới):**
   - `GET /api/mobile/bootstrap`: Gom Profile + Attendance Eligibility + Attendance Policy + Biometric Status + Today Status trong 1 request khi mở app.
   - `POST /api/auth/refresh`: Refresh Token (nếu áp dụng access token ngắn hạn cho Mobile).
5. **Không cần thiết cho Mobile App (giữ nguyên cho Web HRMS):**
   - Toàn bộ `/api/employees/**`, `/api/departments/**`, `/api/positions/**`, `/api/shifts/**`, `/api/shift-assignments/**`, `/api/shift-schedule`, `/api/attendance-adjustments/{id}/decision|pending`, `/api/leave-requests/{id}/decision|pending`, `/api/leave-balances/allocate`, `/api/dashboards/manager`, `/api/dashboards/hr`.
