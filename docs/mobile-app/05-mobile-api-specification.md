# 05 – Đặc Tả API Mobile App (Mobile API Specification)

Tài liệu này tuân thủ tuyệt đối quy ước hiện tại của `hrms-api`:
- **Base Path:** `/api` (`server.servlet.context-path=/api`).
- **Response Wrapper:** `ApiResponse<T>` (`{ "code": 1000, "message": "...", "result": ... }`).
- **Authentication:** `Authorization: Bearer <JWT>` (HS512). Danh tính luôn lấy từ JWT `sub`, **không** nhận `employeeId` từ client.
- **Nguyên tắc:** Tái sử dụng tối đa API hiện có; chỉ đề xuất tạo mới hoặc điều chỉnh ở những điểm thực sự thiếu sau khi audit M1–M7.

---

## 1. Bảng ánh xạ API (API Mapping)

| Nhóm | Chức năng | API hiện tại | Tái sử dụng? | Hành động cần làm |
|---|---|---|---|---|
| **Auth** | Login | `POST /api/auth/log-in` | Có | Dùng trực tiếp. **Sửa bug** `AuthenticationService` đọc `app.jwt.expiration` theo giây thay vì mili-giây (`3600000` giây = 41.6 ngày). |
| **Auth** | Refresh Token | *(Chưa có)* | Không | **Đề xuất tạo mới** `POST /api/auth/refresh` (nếu áp dụng access token ngắn hạn 15–60 phút cho Mobile). |
| **Auth** | Logout | `POST /api/auth/log-out` | Có | Dùng trực tiếp (`invalidated_tokens`). |
| **Auth** | Current User | `GET /api/auth/me` | Có | Dùng được ngay; có thể giữ nguyên cho Web và dùng `/api/mobile/bootstrap` cho Mobile. |
| **Auth** | Change Password | `POST /api/auth/change-password` | Có | Dùng trực tiếp; nên bổ sung `@Valid` ở `AuthenticationController`. |
| **Bootstrap** | Mobile Bootstrap | *(Chưa có)* | Không | **Đề xuất tạo mới** `GET /api/mobile/bootstrap` để trả Profile + Eligibility + Policy + Biometric Status + Available Features. |
| **Biometric** | Consent (Record/Withdraw/List) | `POST/DELETE/GET /api/biometric/consent` | Có | Dùng trực tiếp. |
| **Biometric** | Biometric Status | `GET /api/biometric/profile` | Có | Dùng trực tiếp (lưu ý: hiện ném `400` `1043` khi chưa có profile; Mobile Bootstrap sẽ giúp tránh lỗi 400 khi kiểm tra trạng thái). |
| **Biometric** | Face Enrollment | `POST /api/biometric/enroll` | Điều chỉnh | Hiện nhận `embeddingBase64`. **Cần mở rộng** nhận ảnh (`faceImage` / multipart) để Spring Boot gọi M5.2 trích xuất embedding. |
| **Biometric** | Revoke Profile | `POST /api/biometric/profile/{id}/revoke` | Có | Dùng trực tiếp. |
| **Attendance** | Today's Attendance | `GET /api/attendance/status` | Có | Dùng trực tiếp. |
| **Attendance** | Check-in / Check-out | `POST /api/attendance/check-in`, `/check-out` | Điều chỉnh | Hiện nhận `faceEmbeddingBase64` và chạy `FaceVerificationPlaceholder`. **Cần mở rộng** nhận ảnh, kiểm tra `employee.status == ACTIVE`, `attendanceEligible`, và gọi M5.2. |
| **Attendance** | History & Detail & Attempts | `GET /api/attendance/history`, `/{id}`, `/attempts` | Có | Dùng trực tiếp. |
| **Attendance** | Adjustment Request | `POST /api/attendance-adjustments`, `GET /my` | Có | Dùng trực tiếp. |
| **Shift** | My Schedule | `GET /api/me/schedule?from=&to=` | Có | Dùng trực tiếp (đã lấy `me()` từ JWT, không cần `SHIFT_READ`). |
| **Leave** | Types, Balance, Requests | `GET /api/leave-types`, `/leave-balances`, `/leave-requests/my`, `POST /leave-requests`, `/{id}/cancel` | Có | Dùng trực tiếp. |
| **Dashboard** | Employee Dashboard | `GET /api/dashboards/me` | Có | Dùng trực tiếp cho số liệu tháng & phép trên trang chủ. |

---

## 2. Chi tiết API đề xuất tạo mới

### 2.1. Mobile Bootstrap
- **Mục đích:** Cung cấp đầy đủ ngữ cảnh khởi tạo cho Mobile App trong 1 lần gọi, loại bỏ việc hardcode Role/Policy ở Flutter.
- **Method & Endpoint:** `GET /api/mobile/bootstrap`
- **Authentication & Permission:** Bearer JWT, `@PreAuthorize("isAuthenticated()")`
- **Request DTO:** Không có (lấy `employeeId` từ JWT `sub`).
- **Response DTO (`ApiResponse<MobileBootstrapResponse>`):**
```json
{
  "code": 1000,
  "result": {
    "employee": {
      "employeeId": "uuid",
      "employeeCode": "EMP001",
      "fullName": "Nguyen Van A",
      "email": "a@company.com",
      "phone": "0901234567",
      "avatarUrl": "https://...",
      "status": "ACTIVE",
      "departmentName": "Engineering",
      "positionName": "Backend Developer",
      "roles": ["EMPLOYEE"],
      "permissions": ["ATTENDANCE_CHECKIN", "LEAVE_REQUEST", "..."]
    },
    "eligibility": {
      "attendanceEligible": true,
      "reason": "REQUIRED"
    },
    "policy": {
      "policyId": "uuid",
      "requireFace": true,
      "requireLiveness": true,
      "requireGps": true,
      "maxGpsAccuracyMeters": 100,
      "faceMatchThreshold": 0.80,
      "locations": [
        {
          "locationId": "uuid",
          "locationName": "Headquarters",
          "latitude": 10.775844,
          "longitude": 106.701823,
          "allowedRadiusMeters": 200
        }
      ]
    },
    "biometric": {
      "consentRecorded": true,
      "consentStatus": "RECORDED",
      "profileId": "uuid-or-null",
      "profileStatus": "ACTIVE",
      "faceServiceAvailable": false
    },
    "features": {
      "canCheckIn": true,
      "canEnrollBiometric": true,
      "canRequestLeave": true,
      "canRequestAdjustment": true
    }
  }
}
```
- **Error Codes:** `1006` (UNAUTHENTICATED), `1007` (ACCOUNT_DISABLED nếu nhân viên không `ACTIVE`).
- **Lý do tạo mới:** Hiện `GET /api/auth/me` không có thông tin phòng ban, chức vụ, eligibility, policy và biometric status; nếu Mobile tự gọi 4–5 API rời sẽ chậm và dễ lỗi khi `GET /api/biometric/profile` trả `400` lúc chưa enroll.

### 2.2. Refresh Token (Giai đoạn bảo mật nâng cao)
- **Method & Endpoint:** `POST /api/auth/refresh`
- **Authentication:** Public (`permitAll`), xác thực bằng `refreshToken` hợp lệ (lưu hash trong DB để hỗ trợ rotation & thu hồi khi logout/đổi mật khẩu).
- **Request DTO:** `{ "refreshToken": "..." }` (`@NotBlank`)
- **Response DTO:** `{ "token": "<new_access_jwt>", "refreshToken": "<new_refresh_token>", "authenticated": true }`
- **Error Codes:** `1006` (UNAUTHENTICATED), `1007` (ACCOUNT_DISABLED).
- **Lý do tạo mới:** Access token trên Mobile nên có thời hạn ngắn (ví dụ 15–60 phút) kết hợp Refresh Token Rotation để giảm rủi ro lộ token và không bắt nhân viên đăng nhập lại mỗi ngày.

---

## 3. Chi tiết API hiện có cần điều chỉnh (cho Mobile + M5.2)

### 3.1. Check-in / Check-out với ảnh khuôn mặt
- **Method & Endpoint:** `POST /api/attendance/check-in` và `POST /api/attendance/check-out`
- **Authentication & Permission:** Bearer JWT, `@PreAuthorize("hasAuthority('ATTENDANCE_CHECKIN')")`
- **Thay đổi đề xuất (tương thích ngược):**
  - Hỗ trợ nhận ảnh khuôn mặt từ Mobile (qua `multipart/form-data` hoặc endpoint/field ảnh `faceImageBase64` có giới hạn kích thước, **không** bắt Mobile trích xuất `faceEmbeddingBase64`).
  - Bổ sung kiểm tra `employees.status == 'ACTIVE'` và `attendanceEligible == true` trước khi xử lý.
  - Khi `policy.requireFace == true`: Spring Boot gọi Python Face Service (M5.2) để kiểm tra Liveness + trích xuất/so khớp 1:1 với embedding đã giải mã từ `employee_biometric_profiles`.
- **Validation:** `latitude` `[-90, 90]`, `longitude` `[-180, 180]`, `gpsAccuracyMeters >= 0`, `clientRequestId` (khuyến nghị bắt buộc từ Mobile).
- **Error Codes giữ nguyên & bổ sung:** `1007` (ACCOUNT_DISABLED), `1029` (NO_SHIFT_TODAY), `1030` (NO_ACTIVE_POLICY), `1033` (GPS_ACCURACY_EXCEEDED), `1034` (OUTSIDE_GEOFENCE), `1035` (ALREADY_CHECKED_IN), `1036` (ALREADY_CHECKED_OUT), `1037` (NO_CHECK_IN_YET), `1042` (BIOMETRIC_CONSENT_REQUIRED), `1043` (BIOMETRIC_PROFILE_NOT_FOUND), `1050` (FACE_NO_MATCH), `1051` (FACE_NOT_IMPLEMENTED), `1052` (FACE_SERVICE_UNAVAILABLE), `1053` (PUNCH_RATE_LIMITED), *(đề xuất thêm mã lỗi `LIVENESS_FAILED`, `FACE_IMAGE_INVALID`)*.

### 3.2. Biometric Enrollment với ảnh khuôn mặt
- **Method & Endpoint:** `POST /api/biometric/enroll`
- **Authentication & Permission:** Bearer JWT, `@PreAuthorize("hasAuthority('BIOMETRIC_WRITE')")`
- **Thay đổi đề xuất:**
  - Chuyển sang nhận ảnh khuôn mặt từ Mobile (hoặc endpoint `POST /api/biometric/enroll-image`), Spring Boot gọi Python Face Service (M5.2) để kiểm tra chất lượng ảnh + Liveness + trích xuất embedding, sau đó mã hóa AES-256-GCM và lưu DB.
  - **Không** trả embedding về Mobile App; chỉ trả `EnrollmentResponse` (`profileId`, `status`, `enrolledAt`, `replaced`).
