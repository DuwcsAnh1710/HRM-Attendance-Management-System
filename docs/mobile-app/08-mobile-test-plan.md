# 08 – Kế Hoạch Kiểm Thử & Tiêu Chí Nghiệm Thu (Mobile Test Plan)

> **Nguyên tắc:** Không đánh dấu **Pass** nếu chưa thực sự chạy kiểm thử trên môi trường thật hoặc thiết bị/emulator tương ứng.

---

## 1. Test Cases theo Nhóm Chức Năng

### 1.1. Authentication & Session
| ID | Kịch bản | Điều kiện tiên quyết | Kết quả mong đợi |
|---|---|---|---|
| **TC-AUTH-01** | Login thành công | Tài khoản `ACTIVE`, đúng email/mật khẩu | Nhận JWT (`200 OK`), lưu vào Secure Storage (Keychain/Keystore), gọi Bootstrap và vào Dashboard. |
| **TC-AUTH-02** | Login sai mật khẩu / sai email | Tài khoản bất kỳ | Trả `401` (`code: 1006`), hiển thị thông báo sai thông tin đăng nhập, không lưu token. |
| **TC-AUTH-03** | Token hết hạn / bị thu hồi | JWT hết hạn hoặc đã logout ở phiên khác | Gọi API trả `401`, app tự xóa Secure Storage và điều hướng về màn hình Login. |
| **TC-AUTH-04** | Logout | Đang đăng nhập | Gọi `POST /api/auth/log-out`, `jti` được lưu vào `invalidated_tokens`, xóa token local, quay về Login. |
| **TC-AUTH-05** | Employee `INACTIVE` / `TERMINATED` | Nhân viên có status `INACTIVE` | Từ chối đăng nhập (`1007`) hoặc từ chối chấm công nếu bị khóa sau khi đã login. |

### 1.2. Attendance (GPS + Face)
| ID | Kịch bản | Điều kiện tiên quyết | Kết quả mong đợi |
|---|---|---|---|
| **TC-ATT-01** | Check-in hợp lệ | Có ca hôm nay, trong geofence, GPS chính xác, Face Match + Liveness Pass (nếu bật) | `200 OK`, ghi `attendance` (`firstCheckIn` = server time), `attendance_events`, `checkin_attempts` (`SUCCESS`). |
| **TC-ATT-02** | Check-out hợp lệ | Đã Check-in trong ca, hợp lệ GPS + Face | `200 OK`, cập nhật `lastCheckOut`, tính `totalWorkMinutes`, `earlyLeaveMinutes`. |
| **TC-ATT-03** | GPS ngoài phạm vi | Khoảng cách > `allowedRadiusMeters` | `400` (`code: 1034` `OUTSIDE_GEOFENCE`), ghi attempt `FAILED`, không tạo attendance. |
| **TC-ATT-04** | GPS không chính xác | `gpsAccuracyMeters > maxGpsAccuracyMeters` | `400` (`code: 1033` `GPS_ACCURACY_EXCEEDED`), app hướng dẫn cải thiện tín hiệu GPS. |
| **TC-ATT-05** | Face Mismatch | Policy `requireFace=true`, ảnh không khớp | `400` (`code: 1050` `FACE_NO_MATCH`), từ chối chấm công, ghi attempt `FAILED`. |
| **TC-ATT-06** | Liveness Failed | Policy `requireLiveness=true`, dùng ảnh tĩnh/màn hình | Từ chối chấm công, ghi `liveness_status = FAILED`, hướng dẫn chụp trực tiếp. |
| **TC-ATT-07** | Consent Revoked | Đã `DELETE /api/biometric/consent` | `400` (`code: 1042` `BIOMETRIC_CONSENT_REQUIRED`), điều hướng màn hình Consent. |
| **TC-ATT-08** | Không có Biometric Profile | Có Consent nhưng chưa enroll | `400` (`code: 1043` `BIOMETRIC_PROFILE_NOT_FOUND`), điều hướng màn hình Face Enrollment. |
| **TC-ATT-09** | Duplicate Request / Rate Limit | Gửi trùng `clientRequestId` hoặc bấm liên tiếp < 30s | Trùng `clientRequestId` trả về kết quả attempt cũ (idempotent); bấm mới trong < 30s trả `400` (`1053`). |
| **TC-ATT-10** | Face Service Unavailable | M5.2 chưa chạy hoặc ngắt kết nối | `1051` (`FACE_NOT_IMPLEMENTED`) hoặc `1052` (`FACE_SERVICE_UNAVAILABLE`), app báo chưa khả dụng, **không** bypass. |

### 1.3. Shift Management
| ID | Kịch bản | Kết quả mong đợi |
|---|---|---|
| **TC-SHF-01** | Ngày có phân ca | `/api/me/schedule` & `/api/attendance/status` hiển thị đúng tên ca, giờ vào/ra. |
| **TC-SHF-02** | Ngày không có ca (cuối tuần/ngày nghỉ) | `hasAssignmentToday = false`, `nextAction = NONE`, nút chấm công bị vô hiệu hóa. |
| **TC-SHF-03** | Ca đã kết thúc (`COMPLETED`) | `nextAction = NONE`, hiển thị đã hoàn thành chấm công trong ngày. |
| **TC-SHF-04** | Ca qua ngày (`isOvernight = true`) | Hiển thị đúng ca bắt đầu từ ngày hôm trước/hôm nay theo `workDate` của Backend. |

### 1.4. Leave Management
| ID | Kịch bản | Kết quả mong đợi |
|---|---|---|
| **TC-LVE-01** | Gửi yêu cầu nghỉ phép hợp lệ | `201 Created`, tự tính `totalDays` bỏ qua ngày không có ca, trạng thái `PENDING`. |
| **TC-LVE-02** | Ngày nghỉ không hợp lệ | `endDate < startDate` (`1027`) hoặc trùng đơn đã có (`1057`) hoặc không có ngày làm việc (`1062`). |
| **TC-LVE-03** | Không đủ số dư phép | Hiển thị rõ số dư hiện tại; khi duyệt trên Web không đủ phép sẽ báo lỗi & không trừ âm. |
| **TC-LVE-04** | Xem trạng thái & Hủy đơn | Xem được `PENDING` / `APPROVED` / `REJECTED` / `CANCELLED`; hủy đơn thành công cập nhật trạng thái ngay. |

### 1.5. Mobile Platform & Device (Android & iOS)
| ID | Kịch bản | Kết quả mong đợi |
|---|---|---|
| **TC-MOB-01** | Android (API 24+) & iOS (13+) | Giao diện hiển thị đúng, không tràn màn hình, camera/GPS hoạt động ổn định trên cả 2 HĐH. |
| **TC-MOB-02** | Camera Permission Denied | Hiển thị giải thích và nút mở App Settings; không crash app. |
| **TC-MOB-03** | Location Permission Denied | Hiển thị giải thích và nút mở App Settings; chặn thao tác gửi chấm công. |
| **TC-MOB-04** | Mất kết nối Internet | Hiển thị thông báo mất mạng rõ ràng, giữ nguyên `clientRequestId` để thử lại an toàn. |
| **TC-MOB-05** | App bị đóng / chuyển nền giữa quá trình chấm công | Giải phóng camera đúng lifecycle; khi mở lại kiểm tra `/api/attendance/status` để đồng bộ trạng thái thật từ Backend. |

---

## 2. Kiểm thử Tích hợp & Bảo mật (Integration & Security Tests)
1. **Backend Integration Tests:** Bảo toàn 43 tests hiện có và bổ sung test cho `/api/mobile/bootstrap`, kiểm tra `employees.status == ACTIVE` khi punch, và mock/contract test cho M5.2.
2. **Security Checks:**
   - Kiểm tra token không lưu trong `SharedPreferences` / `UserDefaults`.
   - Kiểm tra request chỉ đi qua HTTPS, không gửi `employeeId` từ client để mạo danh.
   - Kiểm tra log thiết bị & log server không chứa JWT, `embedding`, hay ảnh khuôn mặt plaintext.

---

## 3. Tiêu chí Nghiệm thu Tổng thể (Acceptance Criteria)
- **Backend:** 100% automated tests pass trên local và GitHub Actions CI.
- **Mobile Functional:** 100% test cases từ `TC-AUTH-*`, `TC-ATT-*`, `TC-SHF-*`, `TC-LVE-*`, `TC-MOB-*` được chạy thực tế trên thiết bị Android và iOS và đạt **Pass**.
- **Security & Privacy:** Không phát hiện rò rỉ token/dữ liệu sinh trắc học qua log hoặc local storage plaintext.
