# Sơ đồ nghiệp vụ HRMS

Các sơ đồ mô tả luồng chính trên Web, Mobile và backend. Đường dẫn công khai của `hrms-api` nằm dưới `/api`. Backend gọi face-service qua đường dẫn `/internal/v1`.

## 1. Tuần tự đăng nhập và làm mới phiên

```mermaid
sequenceDiagram
    actor User as Người dùng
    participant Client as Web hoặc Flutter
    participant Api as hrms-api
    participant Db as PostgreSQL

    User->>Client: Nhập tài khoản và mật khẩu
    Client->>Api: POST /api/auth/log-in
    Api->>Db: Kiểm tra tài khoản và lưu refresh token
    Api-->>Client: Access token và refresh token
    Client->>Api: Gọi API với access token
    Api-->>Client: 401 khi access token hết hiệu lực
    Note over Client: Các request đồng thời dùng chung một lần refresh
    Client->>Api: POST /api/auth/refresh
    Api->>Db: Kiểm tra refresh token và trạng thái phiên
    alt Refresh token hợp lệ
        Api->>Db: Thu hồi token cũ và lưu token kế tiếp
        Api-->>Client: Cặp token mới
        Client->>Api: Thử lại request gốc tối đa một lần
        Api-->>Client: Kết quả API
    else Refresh token hết hạn hoặc đã bị thu hồi
        opt Phát hiện dùng lại token đã xoay vòng
            Api->>Db: Thu hồi các refresh token của nhân viên
        end
        Api-->>Client: Từ chối refresh
        Client-->>User: Xóa phiên local và mở đăng nhập
    end
```

Đối chiếu triển khai tại [AuthenticationService](../hrms-api/src/main/java/com/example/hrms/features/auth/AuthenticationService.java), [Axios interceptor](../hrms-web/src/api/client.js) và [Dio interceptor](../hrms_mobile/lib/core/network/dio_client.dart).

## 2. Tuần tự chấm công Face + GPS

```mermaid
sequenceDiagram
    actor Employee as Nhân viên
    participant App as HRMS Mobile
    participant Api as hrms-api
    participant Db as PostgreSQL
    participant Face as face-service

    App->>Api: GET /api/mobile/bootstrap và GET /api/attendance/status trong luồng Trang chủ
    Api-->>App: Chính sách, trạng thái sinh trắc học và ca
    Employee->>App: Mở màn hình Chấm công
    Employee->>App: Bấm Chấm công vào
    opt Chính sách yêu cầu khuôn mặt
        App-->>Employee: Mở camera chụp khuôn mặt
    end
    App->>App: Xin quyền vị trí, lấy tọa độ và độ chính xác GPS
    App->>Api: POST /api/attendance/check-in với clientRequestId
    Api->>Db: Tìm lần thử đã có theo clientRequestId
    alt Request đã được ghi nhận
        Api-->>App: Trả kết quả lần thử trước
    else Request mới
        Api->>Db: Đọc ca và policy đang hiệu lực
        Api->>Api: Kiểm tra GPS và khoảng cách Haversine theo policy
        opt Ca và GPS hợp lệ, policy yêu cầu khuôn mặt
            Api->>Db: Kiểm tra consent và lấy embedding hồ sơ ACTIVE
            opt Consent và hồ sơ đều hợp lệ
                Api->>Face: POST /internal/v1/face/verify
                Face-->>Api: Kết quả so khớp và điểm đối sánh
            end
        end
        alt Tất cả điều kiện đều đạt
            Api->>Db: Lưu phiên chấm công, lần thử và sự kiện
            Api-->>App: SUCCESS
        else Kiểm tra nghiệp vụ thất bại
            Api->>Db: Ghi lần thử FAILED và lý do
            Api-->>App: Mã lỗi như OUTSIDE_GEOFENCE hoặc FACE_NO_MATCH
        end
    end
    App-->>Employee: Hiển thị kết quả
```

Thiết bị thu thập GPS và ảnh theo chính sách, còn backend quyết định kết quả. Sơ đồ tập trung vào check-in. Check-out dùng endpoint riêng và ghi vào phiên tương ứng. [AttendanceService](../hrms-api/src/main/java/com/example/hrms/features/attendance/AttendanceService.java) · [Màn hình chấm công Flutter](../hrms_mobile/lib/features/attendance/attendance_punch_screen.dart)

## 3. Hoạt động cập nhật CCCD qua NFC

```mermaid
flowchart TD
    Start(["Hồ sơ → Cập nhật CCCD qua NFC"]) --> Device{"Android hỗ trợ NFC và NFC đang bật?"}
    Device -->|Chưa| DeviceHelp["Báo thiết bị không hỗ trợ hoặc hướng dẫn bật NFC"]
    Device -->|Có| Input["Quét camera hoặc nhập thông tin MRZ"]
    Input --> Mrz{"Dữ liệu MRZ hợp lệ?"}
    Mrz -->|Không| Input
    Mrz -->|Có| Tap["Áp thẻ và thử truy cập chip bằng PACE hoặc BAC"]
    Tap --> Read{"Đọc được DG1 và dữ liệu khớp MRZ?"}
    Read -->|Không| Retry["Hiển thị lỗi đọc thẻ"]
    Retry --> Input
    Read -->|Có| Preview["Đọc thêm DG13 khi khả dụng và hiển thị bản xem trước"]
    Preview --> Confirm{"Người dùng xác nhận?"}
    Confirm -->|Không| Exit(["Thoát hoặc quét lại"])
    Confirm -->|Có| Api["POST /api/me/identity/nfc"]
    Api --> Check{"Thẻ còn hạn, CCCD duy nhất và khớp hồ sơ?"}
    Check -->|Không| Error["Trả mã lỗi và hướng dẫn đối chiếu"]
    Check -->|Có| Save["Lưu dữ liệu và phương thức NFC_CCCD"]
    Save --> Done(["Tải lại hồ sơ"])
```

Backend lấy nhân viên từ JWT và đối chiếu số CCCD, ngày sinh đã có, cùng họ tên sau khi chuẩn hóa dấu và khoảng trắng. Sai lệch hồ sơ trả `CCCD_PROFILE_MISMATCH`. Sơ đồ biểu diễn việc đọc và đối chiếu dữ liệu hiện có. [NFC reader Kotlin](../hrms_mobile/android/app/src/main/kotlin/com/example/hrms_mobile/CccdNfcReader.kt) · [EmployeeService](../hrms-api/src/main/java/com/example/hrms/features/hr/EmployeeService.java)

## 4. Hoạt động xử lý đơn nghỉ phép

```mermaid
flowchart TD
    Start(["Nhân viên gửi đơn nghỉ phép"]) --> Validate{"Ngày và loại phép hợp lệ, không trùng đơn?"}
    Validate -->|Không| Invalid(["Trả lỗi để nhân viên sửa đơn"])
    Validate -->|Có| Pending["Lưu PENDING và giữ nguyên hạn mức"]
    Pending --> Action{"Hành động tiếp theo?"}
    Action -->|Chủ đơn hủy| CancelPending["Chuyển CANCELLED"]
    Action -->|Người có quyền xử lý| Guard{"Đơn còn PENDING và người xử lý khác người gửi?"}
    Guard -->|Không| Denied(["Từ chối thao tác"])
    Guard -->|Có| Decision{"Duyệt hay từ chối?"}
    Decision -->|Từ chối| Rejected["Chuyển REJECTED"]
    Decision -->|Duyệt| Balance{"Hạn mức đủ?"}
    Balance -->|Không| Rollback(["Báo lỗi, giữ PENDING và giữ nguyên hạn mức"])
    Balance -->|Có| Approved["Chuyển APPROVED, trừ số dư và ghi USAGE"]
    Approved --> Notify["Tạo thông báo quyết định cho nhân viên"]
    Rejected --> Notify
    Approved -->|Chủ đơn hủy sau duyệt| Refund["Hoàn số dư, ghi REFUND và chuyển CANCELLED"]
```

Trừ phép và ghi `USAGE` cùng giao dịch với quyết định duyệt. Hủy đơn đã duyệt ghi thêm `REFUND` vào lịch sử giao dịch. [LeaveService](../hrms-api/src/main/java/com/example/hrms/features/leave/LeaveService.java) · [NotificationService](../hrms-api/src/main/java/com/example/hrms/features/notification/NotificationService.java)
