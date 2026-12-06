# 03 – Yêu Cầu Chức Năng & Giao Diện Mobile App

## 1. Yêu cầu chức năng (Functional Requirements)

### 1.1. Authentication & Session
- **FR-M01 – Splash & Session Check:** Kiểm tra token trong Secure Storage khi mở app; gọi `/api/mobile/bootstrap` (hoặc `/api/auth/me`) để xác thực phiên còn hiệu lực.
- **FR-M02 – Login:** Đăng nhập bằng email (`username`) và mật khẩu. Xử lý rõ thông báo khi sai thông tin (`1006`), tài khoản bị vô hiệu hóa (`1007`), hoặc không thuộc diện sử dụng Mobile App.
- **FR-M03 – Logout:** Gọi `POST /api/auth/log-out` để thu hồi JWT (`invalidated_tokens`), xóa toàn bộ token và cache nhạy cảm ở local.
- **FR-M04 – Refresh Session / Expired / Unauthorized:** Tự động làm mới token nếu Backend hỗ trợ Refresh Token; nếu hết hạn hoặc nhận `401 Unauthorized` thì xóa phiên và điều hướng về Login kèm thông báo phiên hết hạn.
- **FR-M05 – Account Inactive:** Nếu nhân viên chuyển sang `INACTIVE`/`TERMINATED`, mọi thao tác bị từ chối và hiển thị màn hình thông báo tài khoản không còn hoạt động.

### 1.2. Dashboard (Trang chủ nhân viên)
- **FR-M06 – Tổng quan cá nhân:** Hiển thị tên, mã nhân viên, chức vụ/phòng ban.
- **FR-M07 – Trạng thái chấm công hôm nay:** Hiển thị ca làm việc hôm nay, giờ `firstCheckIn`, `lastCheckOut`, nút thao tác nhanh (`Check-in` / `Check-out` / `Đã hoàn tất` / `Không có ca` / `Miễn chấm công`).
- **FR-M08 – Thống kê nhanh:** Số ngày công trong tháng, số lần đi muộn, tổng phút làm việc, số đơn nghỉ phép đang chờ duyệt và số ngày phép năm còn lại (từ `/api/dashboards/me`).

### 1.3. Biometric (Sinh trắc học khuôn mặt)
- **FR-M09 – Kiểm tra trạng thái Biometric:** Hiển thị trạng thái Consent (`RECORDED` / `WITHDRAWN` / chưa đồng ý) và Face Profile (`ACTIVE` / `REVOKED` / chưa đăng ký).
- **FR-M10 – Biometric Consent:** Hiển thị đầy đủ nội dung chính sách xử lý dữ liệu khuôn mặt; nhân viên phải xác nhận đồng ý (`POST /api/biometric/consent`) trước khi chụp đăng ký.
- **FR-M11 – Face Enrollment:** Hướng dẫn đặt khuôn mặt vào khung hình, chụp ảnh qua camera trước và gửi lên Spring Boot.
  - **Ràng buộc:** Không giả lập thành công. Nếu Python Face Service (M5.2) chưa sẵn sàng (`FACE_NOT_IMPLEMENTED` / `FACE_SERVICE_UNAVAILABLE`), hiển thị rõ thông báo *"Chức năng nhận diện khuôn mặt hiện chưa khả dụng"*.
- **FR-M12 – Revoke Consent:** Cho phép nhân viên thu hồi đồng ý (`DELETE /api/biometric/consent`), tự động vô hiệu hóa profile đang `ACTIVE` và cảnh báo tác động nếu policy yêu cầu Face để chấm công.

### 1.4. Attendance (Chấm công & Lịch sử)
- **FR-M13 – Check-in / Check-out:**
  - Xin quyền Camera & GPS (Fine Location).
  - Kiểm tra `gpsAccuracyMeters` và tọa độ thực tế, tạo `clientRequestId` (UUID v4) cho mỗi lần bấm để chống gửi trùng.
  - Chụp ảnh khuôn mặt (nếu policy `requireFace = true`) và gửi lên Spring Boot.
  - Hiển thị kết quả từ Backend: giờ server, trạng thái đúng giờ / đi muộn / về sớm, địa điểm hợp lệ.
- **FR-M14 – Xử lý đầy đủ các tình huống lỗi chấm công:**
  - `Face Match` → Cho phép hoàn tất chấm công và hiển thị kết quả.
  - `Face Mismatch` (`1050`) → Từ chối chấm công, cho phép thử lại (tôn trọng rate limit 30s).
  - `Liveness Failed` → Từ chối chấm công, hướng dẫn chụp lại ở nơi đủ sáng, không dùng ảnh/màn hình.
  - `GPS Invalid` (`1033`) → Thông báo độ chính xác GPS vượt ngưỡng cho phép, gợi ý ra vùng thoáng/bật độ chính xác cao.
  - `Outside Work Location` (`1034`) → Thông báo đang ở ngoài bán kính cho phép (`distanceFromLocationMeters`).
  - `No Biometric Profile` (`1043`) → Điều hướng sang màn hình Face Enrollment.
  - `Consent Revoked` (`1042`) → Điều hướng sang màn hình Biometric Consent.
  - `Employee Inactive` (`1007`) → Khóa thao tác và đăng xuất.
  - `Duplicate Request` (`1053` / `1054`) → Ngăn double-tap ở UI; nếu server trả về kết quả replay theo `clientRequestId` thì hiển thị kết quả đó, nếu dính rate limit 30s thì đếm ngược.
  - `Face Service Unavailable` (`1051` / `1052`) → Thông báo dịch vụ khuôn mặt đang bảo trì/chưa khả dụng; gợi ý gửi yêu cầu điều chỉnh công (nếu chính sách cho phép).
  - `Location Permission Denied` → Hiển thị hướng dẫn mở Settings cấp quyền vị trí.
- **FR-M15 – Lịch sử & Chi tiết chấm công:** Xem danh sách ngày công theo khoảng thời gian (`/api/attendance/history`), chi tiết từng ngày (`/api/attendance/{id}`) và lịch sử các lần thử (`/api/attendance/attempts`).
- **FR-M16 – Yêu cầu điều chỉnh công:** Gửi yêu cầu điều chỉnh (`/api/attendance-adjustments`) và xem trạng thái (`/api/attendance-adjustments/my`). Không có duyệt trên Mobile.

### 1.5. Shift (Ca làm việc)
- **FR-M17 – Xem ca hôm nay & lịch làm việc:** Hiển thị ca hôm nay và lịch tuần/tháng qua `/api/me/schedule?from=...&to=...` (bao gồm ca qua ngày `isOvernight`).

### 1.6. Leave (Nghỉ phép)
- **FR-M18 – Xem số ngày phép & lịch sử đơn:** Xem số ngày phép còn lại theo năm (`/api/leave-balances`), danh sách loại phép (`/api/leave-types`), danh sách đơn đã gửi (`/api/leave-requests/my`).
- **FR-M19 – Tạo & Hủy đơn nghỉ phép:** Gửi đơn mới (`/api/leave-requests` với `FULL_DAY` / `MORNING` / `AFTERNOON`) và hủy đơn của bản thân (`/api/leave-requests/{id}/cancel`). Không có chức năng duyệt.

### 1.7. Profile & Settings
- **FR-M20 – Hồ sơ cá nhân & Đổi mật khẩu:** Xem thông tin cá nhân/công việc, đổi mật khẩu (`/api/auth/change-password`), xem trạng thái quyền Camera/GPS, và Logout.

---

## 2. Yêu cầu phi chức năng (Non-Functional Requirements)

| Nhóm | Yêu cầu cụ thể |
|---|---|
| **Hiệu năng** | Thời gian mở app đến Dashboard < 2 giây (trên mạng 4G); thao tác chụp ảnh + gửi chấm công hoàn tất < 5 giây (phụ thuộc Python Face Service). |
| **Nền tảng** | Flutter 1 codebase cho Android (minSdk 24 / Android 7.0+) và iOS (iOS 13.0+). |
| **Bảo mật** | Chỉ giao tiếp qua HTTPS (TLS 1.2+); lưu JWT trong Android Keystore / iOS Keychain (`flutter_secure_storage`); không lưu ảnh khuôn mặt vào thư viện ảnh máy; không log token hoặc dữ liệu sinh trắc học. |
| **Độ tin cậy** | Có `clientRequestId` chống double-submit; xử lý mất mạng/timeout rõ ràng; không đóng băng UI khi camera/GPS đang khởi tạo. |
| **Timezone** | Mọi đánh giá ngày công và ca làm việc tuân theo múi giờ `Asia/Ho_Chi_Minh` do Backend quyết định; không dùng giờ máy client làm giờ chấm công. |

---

## 3. Danh sách Màn hình (12 màn hình)

| STT | Tên màn hình | Mục đích chính |
|---|---|---|
| 1 | **Splash** | Kiểm tra token, tải bootstrap, điều hướng Login hoặc Dashboard |
| 2 | **Login** | Đăng nhập bằng email & mật khẩu |
| 3 | **Dashboard** | Trạng thái chấm công hôm nay, ca làm việc, nút Check-in/out nhanh, tóm tắt tháng & phép |
| 4 | **Attendance** | Màn hình thực hiện chấm công (kiểm tra GPS, điều kiện policy, nút chụp xác thực) |
| 5 | **Face Enrollment** | Đọc/xác nhận Biometric Consent và chụp ảnh đăng ký khuôn mặt |
| 6 | **Face Verification** | Camera preview + hướng dẫn chụp ảnh xác thực khuôn mặt khi Check-in/Check-out |
| 7 | **Shift Schedule** | Lịch ca làm việc cá nhân theo tuần/tháng |
| 8 | **Attendance History** | Lịch sử chấm công, chi tiết giờ vào/ra, lịch sử attempts và gửi điều chỉnh công |
| 9 | **Leave Balance** | Số dư các loại phép theo năm & lịch sử đơn nghỉ phép |
| 10 | **Leave Request** | Form tạo yêu cầu nghỉ phép mới |
| 11 | **Profile** | Thông tin cá nhân, thông tin công việc, trạng thái sinh trắc học |
| 12 | **Settings** | Đổi mật khẩu, quản lý Consent sinh trắc học, kiểm tra quyền Camera/Location, Đăng xuất |

---

## 4. Tiêu chí nghiệm thu chức năng (Acceptance Criteria)
1. Mọi màn hình nhân viên đều hoạt động đúng với dữ liệu từ Spring Boot Backend, **không** hiển thị chức năng duyệt đơn của Manager/HR.
2. Nếu nhân viên không thuộc diện chấm công (`attendanceEligible = false`), app không cho phép vào luồng Check-in/Check-out.
3. Khi M5.2 chưa bật (`FACE_NOT_IMPLEMENTED`), app hiển thị thông báo rõ ràng, không giả lập kết quả thành công.
4. Toàn bộ dữ liệu nhạy cảm (token, ảnh tạm) được xử lý an toàn theo tiêu chuẩn Android và iOS.
