# 01 – Phạm Vi Người Dùng Mobile App (User Scope)

## 1. Mục tiêu & Định hướng
Ứng dụng di động HRMS (Flutter – Android & iOS) là **kênh thao tác cá nhân** dành riêng cho **người lao động thuộc diện phải chấm công**. Ứng dụng **không** thay thế Web HRMS trong các tác vụ quản trị nhân sự hoặc phê duyệt.

Nguyên tắc cốt lõi:
- **Không hardcode theo Role/Chức danh:** Một tài khoản có Role `EMPLOYEE` có thể được miễn chấm công, ngược lại `MANAGER`, `HR`, `ADMIN` vẫn phải chấm công nếu chính sách công ty yêu cầu.
- **Tách biệt 3 lớp kiểm soát:**
  1. **RBAC (Role-Based Access Control):** Quyền thực hiện thao tác API (`ATTENDANCE_CHECKIN`, `LEAVE_REQUEST`, `BIOMETRIC_WRITE`, v.v.).
  2. **Attendance Eligibility:** Nhân viên có thuộc diện phải chấm công hay không (dữ liệu & lịch phân ca).
  3. **Attendance Policy:** Quy định và phương thức chấm công áp dụng (`require_gps`, `require_face`, `require_liveness`, bán kính geofence, ngưỡng khớp khuôn mặt).

---

## 2. Điều kiện để sử dụng Mobile App

Một người dùng được phép đăng nhập và thực hiện nghiệp vụ chấm công trên Mobile App khi thỏa mãn **đồng thời** các điều kiện sau:

| STT | Điều kiện | Hiện trạng Backend (kiểm chứng từ code) | Yêu cầu cần đạt |
|---|---|---|---|
| 1 | **Trạng thái nhân viên (`employees.status`)** | Kiểm tra `ACTIVE` khi `/auth/log-in` (`AuthenticationService.java`). Tuy nhiên `SecurityConfig.jwtDecoder` và `AttendanceService.punch()` **chưa** kiểm tra lại `status == ACTIVE` trên từng request sau khi đã có JWT. | Nhân viên `INACTIVE` / `TERMINATED` phải bị từ chối đăng nhập và từ chối mọi thao tác chấm công/sinh trắc học ngay cả khi JWT cũ chưa hết hạn. |
| 2 | **Tài khoản đăng nhập hợp lệ** | Đăng nhập qua `employees.email` + `password_hash` (BCrypt), trả về JWT HS512. | Tài khoản tồn tại, đúng mật khẩu, token chưa bị thu hồi (`invalidated_tokens`) và không cũ hơn `password_changed_at`. |
| 3 | **Quyền RBAC phù hợp** | Role `EMPLOYEE` mặc định có: `ATTENDANCE_CHECKIN`, `ATTENDANCE_ADJUST`, `ATTENDANCE_READ`, `LEAVE_REQUEST`, `LEAVE_READ`, `BIOMETRIC_READ`, `BIOMETRIC_WRITE`, `DEVICE_WRITE`. | Có các permission tối thiểu cho nghiệp vụ nhân viên; nhân viên thuộc diện Mobile cần quyền `ATTENDANCE_CHECKIN`. |
| 4 | **Attendance Eligibility** | Bảng `employees` (ERD 3.0) **chưa có cột** `attendance_required` / `is_attendance_exempt`. Hiện tại Backend chỉ kiểm tra gián tiếp qua việc có `employee_shift_assignments` trong ngày hay không. | Cần bổ sung cơ chế xác định `attendanceEligible` ở Backend (tránh dựa vào Role) để Mobile Bootstrap quyết định cho phép vào màn hình chấm công hay hiển thị trạng thái miễn chấm công. |
| 5 | **Attendance Policy hợp lệ** | `attendance_policies` hiện truy vấn chính sách `ACTIVE` theo ngày (`findActiveByDate`). | Chính sách xác định rõ `require_gps`, `require_face`, `require_liveness`, `max_gps_accuracy_meters`, `face_match_threshold` và `work_locations`. |

> **Phân biệt trạng thái nhân viên và trạng thái tài khoản:** Trong ERD 3.0 hiện tại, hệ thống đã hợp nhất đăng nhập vào bảng `employees` (không dùng `legacy_users`), do đó `employees.status` (`ACTIVE`, `INACTIVE`, `TERMINATED`, v.v.) vừa đại diện cho trạng thái nhân sự vừa kiểm soát quyền đăng nhập. Dù vậy, tầng nghiệp vụ (`AttendanceService`, `BiometricService`, `LeaveService`) vẫn phải kiểm tra `employees.status == 'ACTIVE'` để chặn token còn hạn của nhân viên vừa nghỉ việc.

---

## 3. Ma trận Nhóm Người Dùng

| Nhóm người dùng | Sử dụng Mobile App? | Chấm công trên Mobile? | Chức năng được phép trên Mobile | Chức năng KHÔNG có trên Mobile (dùng Web HRMS) |
|---|---|---|---|---|
| **Employee** | Theo Eligibility & Policy | Theo Policy | Check-in/Check-out (GPS + Face), xem trạng thái & lịch sử chấm công, xem ca/lịch làm việc, gửi/xem/hủy đơn nghỉ phép, gửi/xem điều chỉnh công, quản lý Consent & Face Enrollment, đổi mật khẩu | Quản lý nhân sự, phân ca, duyệt đơn |
| **Team Leader** | Theo Eligibility & Policy | Theo Policy | Chức năng nhân viên (như trên) | Duyệt nghỉ phép, duyệt điều chỉnh công của team |
| **Manager** | Theo Eligibility & Policy | Theo Policy | Chức năng nhân viên (nếu thuộc diện chấm công) | Duyệt nghỉ phép (`LEAVE_APPROVE`), duyệt điều chỉnh công (`ATTENDANCE_ADJUST_APPROVE`), Dashboard quản lý (`/dashboards/manager`) |
| **HR** | Theo Eligibility & Policy | Theo Policy (nếu công ty yêu cầu) | Chức năng nhân viên (nếu thuộc diện chấm công) | Quản lý hồ sơ nhân sự, phòng ban, chức vụ, phân bổ ngày phép, Dashboard HR (`/dashboards/hr`) |
| **Admin** | Theo Eligibility & Policy | Theo Policy (nếu công ty yêu cầu) | Chức năng nhân viên (nếu thuộc diện chấm công) | Quản trị hệ thống, RBAC, cấu hình Location/Policy |
| **Director** | Theo chính sách công ty | Theo chính sách công ty | Chức năng nhân viên (nếu thuộc diện chấm công); nếu miễn chấm công thì không cần dùng Mobile App | Báo cáo điều hành, phê duyệt trên Web HRMS |

---

## 4. User Personas

### Persona 1: Nhân viên văn phòng / Hiện trường (Nguyễn Văn A)
- **Bối cảnh:** Làm việc theo ca hành chính (08:00–17:00) hoặc ca xoay, sử dụng smartphone Android/iOS cá nhân.
- **Nhu cầu chính:** Mở app buổi sáng → bấm Check-in (chụp ảnh khuôn mặt + GPS) trong < 10 giây → xem giờ vào/ra → cuối tháng xem lại lịch sử công và số ngày phép còn lại.
- **Ràng buộc:** Không quan tâm đến chức năng quản trị, cần thông báo lỗi rõ ràng khi đứng ngoài geofence hoặc GPS yếu.

### Persona 2: Trưởng nhóm / Quản lý phải chấm công (Trần Thị B)
- **Bối cảnh:** Vẫn phải chấm công hàng ngày theo chính sách công ty, nhưng duyệt đơn của nhân viên trên Web HRMS.
- **Nhu cầu trên Mobile:** Chỉ dùng để chấm công cá nhân, xem ca làm việc và gửi đơn nghỉ phép của bản thân.
- **Ràng buộc:** Không thực hiện duyệt đơn trên Mobile App để tránh sai lệch luồng phê duyệt và tối giản giao diện di động.

---

## 5. Dữ liệu Mobile Bootstrap đề xuất

Để Mobile App không hardcode theo Role, Backend cần cung cấp (qua endpoint bootstrap hoặc mở rộng thông tin người dùng) các nhóm dữ liệu sau khi đăng nhập thành công:
1. **Employee Profile:** `employeeId`, `employeeCode`, `fullName`, `email`, `phone`, `avatarUrl`, `status`, `departmentName`, `positionName`, `roles`, `permissions`.
2. **Attendance Eligibility:** `attendanceEligible` (boolean), `eligibilityReason` (ví dụ: `REQUIRED`, `EXEMPT`, `NO_SHIFT_ASSIGNED`, `EMPLOYEE_INACTIVE`).
3. **Attendance Policy:** `policyId`, `requireFace`, `requireLiveness`, `requireGps`, `maxGpsAccuracyMeters`, `faceMatchThreshold`, danh sách `workLocations` (tên, tọa độ, bán kính cho phép).
4. **Biometric Status:** `consentRecorded` (boolean), `consentStatus`, `profileStatus` (`NONE` / `ACTIVE` / `REVOKED` / `PURGED`), `faceServiceAvailable` (boolean – phản ánh trạng thái M5.2).
5. **Available Features:** Danh sách cờ tính năng mà user được hiển thị trên UI (suy ra từ `permissions` + `eligibility` + `policy`), ví dụ: `canCheckIn`, `canEnrollBiometric`, `canRequestLeave`, `canRequestAdjustment`.
6. **Shift Information:** Thông tin ca hôm nay (`todayShift`) và trạng thái chấm công hiện tại (`nextAction`: `CHECK_IN` / `CHECK_OUT` / `NONE`).
