# 04 – Thiết Kế Luồng Nghiệp Vụ (Mobile User Flows)

## 1. Luồng Đăng nhập & Khởi tạo Phiên (Login Flow)

```mermaid
sequenceDiagram
    participant M as Mobile App (Flutter)
    participant S as Secure Storage
    participant B as Spring Boot API
    participant DB as PostgreSQL

    M->>S: Đọc JWT (khi mở Splash)
    alt Có JWT
        M->>B: GET /api/mobile/bootstrap (Bearer JWT)
        alt 200 OK & ACTIVE
            B-->>M: Profile + Eligibility + Policy + BiometricStatus
            M->>M: Điều hướng Dashboard
        else 401 Unauthorized / Account Inactive
            M->>S: Xóa JWT
            M->>M: Điều hướng Login
        end
    else Không có JWT
        M->>M: Hiển thị Login
    end

    Note over M,B: Người dùng nhập email + password
    M->>B: POST /api/auth/log-in (HTTPS)
    B->>DB: Kiểm tra email, BCrypt password, status='ACTIVE'
    alt Hợp lệ
        B-->>M: 200 OK { token, authenticated: true }
        M->>S: Lưu JWT vào Keychain / Keystore (KHÔNG dùng SharedPreferences)
        M->>B: GET /api/mobile/bootstrap
        B-->>M: Dữ liệu khởi tạo Dashboard
        M->>M: Vào Dashboard
    else Sai thông tin / Tài khoản bị khóa
        B-->>M: 401 (1006) hoặc 400 (1007 Account disabled)
        M->>M: Hiển thị thông báo lỗi
    end
```

**Đánh giá lưu trữ token trên Android & iOS:**
- **Tuyệt đối không** dùng `SharedPreferences` (Android) hay `UserDefaults` (iOS) vì lưu dạng plaintext, dễ bị đọc khi root/jailbreak hoặc backup.
- Sử dụng `flutter_secure_storage`:
  - **Android:** Mã hóa AES bằng **Android Keystore** (`EncryptedSharedPreferences` / Keystore-backed cipher).
  - **iOS:** Lưu trong **iOS Keychain** (`kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`).

---

## 2. Luồng Chấm công (Attendance Check-in / Check-out Flow)

```mermaid
sequenceDiagram
    participant U as Nhân viên
    participant M as Mobile App (Flutter)
    participant B as Spring Boot API
    participant P as Python Face Service (M5.2)
    participant DB as PostgreSQL

    U->>M: Bấm Check-in / Check-out
    M->>M: Kiểm tra Eligibility & Policy từ Bootstrap
    M->>M: Xin quyền GPS & Camera (nếu Policy yêu cầu)
    alt Từ chối quyền GPS hoặc Camera
        M->>U: Thông báo lỗi & nút mở Cài đặt thiết bị
    else Đã cấp quyền
        M->>M: Lấy tọa độ (lat, lng, accuracy) & sinh clientRequestId (UUID)
        alt Policy requireFace = true
            M->>U: Mở Camera trước chụp ảnh khuôn mặt
        end
        M->>B: POST /api/attendance/check-in (or check-out) qua HTTPS
        Note right of M: Header: Bearer JWT<br/>Body: lat, lng, gpsAccuracy, clientRequestId, faceImage

        B->>B: 1. Xác thực JWT & lấy employeeId từ JWT sub (KHÔNG nhận từ client)
        B->>DB: 2. Kiểm tra Employee Status == ACTIVE & Attendance Eligibility
        B->>DB: 3. Kiểm tra Idempotency (clientRequestId) & Rate Limit (30s)
        B->>DB: 4. Kiểm tra Shift hôm nay & Active Attendance Policy
        alt Policy requireGps = true
            B->>B: 5. Kiểm tra gpsAccuracyMeters <= max & khoảng cách Haversine <= radius
        end
        alt Policy requireFace = true
            B->>DB: 6. Kiểm tra Biometric Consent (RECORDED) & Profile (ACTIVE)
            B->>B: 7. Giải mã embedding đã lưu (AES-256-GCM)
            B->>P: 8. Gửi ảnh chụp + embedding tham chiếu sang Python Face Service
            P-->>B: 9. Trả về livenessStatus, faceMatchScore, matchResult
        end
        B->>B: 10. Quyết định kết quả cuối cùng (theo server time Asia/Ho_Chi_Minh)
        B->>DB: 11. Lưu checkin_attempts + attendance + attendance_events
        B-->>M: 12. Trả kết quả (200 OK hoặc mã lỗi nghiệp vụ)
        M->>U: Hiển thị kết quả chấm công
    end
```

**Nguyên tắc bất biến:**
- Mobile **không** gửi `employee_id` để định danh; Backend lấy từ JWT `sub`.
- Mobile **không** tự trích xuất hay gửi `embedding`; Mobile gửi **ảnh**, Spring Boot điều phối Python Face Service.
- Mobile **không** tự tính hay quyết định đạt/trượt GPS hay Face; Spring Boot là nơi quyết định cuối cùng.

---

## 3. Luồng Đăng ký Khuôn mặt (Biometric Enrollment Flow)

```mermaid
sequenceDiagram
    participant U as Nhân viên
    participant M as Mobile App (Flutter)
    participant B as Spring Boot API
    participant P as Python Face Service (M5.2)
    participant DB as PostgreSQL

    U->>M: Mở màn hình Biometric / Face Enrollment
    M->>B: GET /api/biometric/consent & GET /api/biometric/profile
    alt Chưa có Consent RECORDED
        M->>U: Hiển thị điều khoản xử lý dữ liệu sinh trắc học
        U->>M: Đồng ý
        M->>B: POST /api/biometric/consent { purpose: "attendance_checkin" }
        B->>DB: Lưu BiometricConsent (status = RECORDED)
    end
    U->>M: Chụp ảnh khuôn mặt qua Camera trước
    M->>B: POST /api/biometric/enroll (JWT + ảnh khuôn mặt)
    B->>DB: Kiểm tra Employee ACTIVE & Consent RECORDED
    B->>P: Gửi ảnh khuôn mặt sang Python Face Service
    P->>P: Face Detection + Image Quality + Liveness + Trích xuất Embedding
    alt Ảnh đạt chuẩn
        P-->>B: Trả Embedding + modelVersion + dimension
        B->>B: Mã hóa Embedding bằng AES-256-GCM (keyVersion)
        B->>DB: Vô hiệu hóa profile cũ (REPLACED) & lưu profile mới (ACTIVE) + History
        B-->>M: 201 Created { profileId, status: "ACTIVE", enrolledAt, replaced }
        M->>U: Thông báo đăng ký thành công (KHÔNG trả embedding về Mobile)
    else Ảnh không đạt / Liveness fail / Service lỗi
        P-->>B: Lỗi chất lượng / Liveness / Unavailable
        B-->>M: 4xx / 5xx với mã lỗi rõ ràng
        M->>U: Hướng dẫn chụp lại hoặc thông báo dịch vụ chưa khả dụng
    end
```

---

## 4. Luồng Gửi Đơn Nghỉ Phép (Leave Request Flow)

```mermaid
sequenceDiagram
    participant U as Nhân viên
    participant M as Mobile App (Flutter)
    participant B as Spring Boot API
    participant DB as PostgreSQL

    U->>M: Mở mục Nghỉ phép
    M->>B: GET /api/leave-balances?year=YYYY & GET /api/leave-types
    B-->>M: Số ngày phép còn lại + Danh sách loại phép ACTIVE
    U->>M: Chọn loại phép, ngày bắt đầu/kết thúc, buổi (FULL_DAY/MORNING/AFTERNOON), lý do
    M->>B: POST /api/leave-requests
    B->>DB: Kiểm tra loại phép, trùng ngày (overlap), tính totalDays theo lịch ca
    alt Hợp lệ
        B->>DB: Lưu LeaveRequest (status = PENDING, chưa trừ số dư phép)
        B-->>M: 201 Created { requestId, totalDays, status: "PENDING" }
        M->>U: Hiển thị đơn ở trạng thái Chờ duyệt
        Note over B,DB: Quản lý thực hiện duyệt/từ chối trên Web HRMS
    else Lỗi (trùng ngày / không có ngày làm việc trong ca)
        B-->>M: 400 Bad Request (1057 / 1062)
        M->>U: Hiển thị thông báo lỗi cụ thể
    end
```

---

## 5. Luồng Xử lý Lỗi Tổng Quát (Error Flow)

| Nhóm lỗi | HTTP / ErrorCode | Hành động trên Mobile App |
|---|---|---|
| Phiên hết hạn / Token bị thu hồi | `401` (`1006`) | Xóa Secure Storage, chuyển về Login, hiện thông báo *"Phiên đăng nhập đã hết hạn"*. |
| Tài khoản bị khóa / nghỉ việc | `400` / `403` (`1007`) | Xóa phiên, hiển thị thông báo liên hệ HR/Admin. |
| Không có quyền RBAC | `403` (`1010`) | Ẩn nút thao tác nếu thiếu quyền; nếu gọi trực tiếp thì báo *"Bạn không có quyền thực hiện"*. |
| Lỗi GPS / Geofence | `400` (`1033`, `1034`) | Hiển thị khoảng cách/độ chính xác hiện tại và hướng dẫn di chuyển hoặc bật GPS chính xác cao. |
| Thiếu Consent / Profile | `400` (`1042`, `1043`) | Điều hướng trực tiếp đến màn hình Consent hoặc Face Enrollment. |
| Face Service chưa sẵn sàng | `400` / `503` (`1051`, `1052`) | Hiển thị thông báo dịch vụ chưa khả dụng, **không** cho phép tự ý bypass nếu policy bắt buộc. |
| Rate limit / Double submit | `400` (`1053`, `1054`) | Khóa nút bấm khi đang gọi API; nếu dính 30s cooldown thì hiển thị đếm ngược. |
| Mất kết nối / Timeout | Network error | Hiển thị nút *"Thử lại"* giữ nguyên `clientRequestId` để đảm bảo idempotency. |
