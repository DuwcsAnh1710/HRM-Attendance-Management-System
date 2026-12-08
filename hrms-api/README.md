# HRMS API

Backend Java 21 và Spring Boot 4.1 cho hệ thống quản lý nhân sự, chấm công và nghỉ phép. Dùng Spring Security, JWT, Spring Data JPA, PostgreSQL 18 và Flyway. Flyway quản lý schema V1–V16, còn Hibernate kiểm tra mapping với `ddl-auto=validate`. ERD tham chiếu nằm tại [HRMS ERD 3.0](HRMS_ERD_PostgreSQL_3.0.mmd).

## Chạy development

Từ thư mục gốc monorepo, tạo `.env` từ `.env.example` và cấu hình `POSTGRES_PASSWORD`, `FACE_API_KEY`, `JWT_SECRET` (từ 64 byte) và `BIOMETRIC_ENC_KEY` (32 byte mã hóa Base64). Với DB mới, đặt `FLYWAY_ADMIN_EMAIL` và `FLYWAY_ADMIN_PASSWORD_HASH` trước khi chạy V4 nếu cần tài khoản quản trị. Dùng hash BCrypt và trích dẫn theo định dạng dotenv khi chạy Compose. Chuẩn bị model theo [README face-service](../face-service/README.md).

```sh
docker compose --profile full up -d --build
```

Compose publish API tại `http://localhost:8081/api`. Swagger development tại `/api/swagger-ui.html` khi `API_DOCS_ENABLED=true`, health tại `/api/actuator/health`. Sau khi đổi code Java, chạy `docker compose --profile full up -d --build hrms-api`.

Khi chạy Java trên host, khởi động PostgreSQL bằng `docker compose up -d postgres` từ thư mục gốc. Chạy lệnh bên dưới trong `hrms-api`, với `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` và các khóa đã cấu hình trong môi trường hoặc file `hrms-api/.env`. Đặt `FACE_SERVICE_URL` và `FACE_SERVICE_API_KEY` nếu dùng dịch vụ khuôn mặt có thể truy cập từ host.

```powershell
$env:JAVA_TOOL_OPTIONS = '-Duser.timezone=Asia/Ho_Chi_Minh'
$env:SERVER_PORT = '8081'
.\mvnw.cmd spring-boot:run
```

## API và phân quyền

Đường dẫn dưới đây tương đối với `/api`. Phản hồi JSON thành công theo wrapper `{"code":1000,"result":...}`. Endpoint CSV trả file `text/csv` UTF-8 có BOM.

| Nhóm | Endpoint chính |
|---|---|
| Xác thực | `POST /auth/log-in`, `POST /auth/refresh`, `POST /auth/logout`, `GET /auth/me` |
| Mật khẩu | `POST /auth/forgot-password`, `POST /auth/reset-password`, `POST /auth/change-password` |
| Nhân sự | `/employees`, `/departments`, `/positions`, `POST /me/identity/nfc` |
| Chấm công | `/attendance/status`, `/attendance/check-in`, `/attendance/check-out`, `/attendance/history`, `/attendance/attempts`, `/attendance-adjustments` |
| Ca và địa điểm | `/shifts`, `/shift-assignments`, `/me/schedule`, `/work-locations` với `LOCATION_READ/WRITE`, `/attendance-policies` với `POLICY_READ/WRITE` |
| Nghỉ phép và dashboard | `/leave-types`, `/leave-requests`, `/leave-balances`, `/dashboards/me`, `/dashboards/manager`, `/dashboards/hr` |
| Sinh trắc học | `/biometric/consent`, `/biometric/enroll-image`, `/biometric/profile`; Admin/HR dùng `/admin/biometric/employees` với `BIOMETRIC_READ/WRITE` |
| Thiết bị | `GET /devices`, `GET /devices/{id}`, `PATCH /devices/{id}/status`, `DELETE /devices/{id}` với `DEVICE_READ/WRITE` |
| RBAC và audit | `/roles`, `/accounts`, `PUT /roles/{roleId}/permissions` với `RBAC_MANAGE`; `GET /admin/audit-logs` cho người có `RBAC_MANAGE` hoặc HR có `EMPLOYEE_WRITE` |
| Xuất báo cáo | `GET /attendance/export?month=YYYY-MM`, `GET /leaves/export?year=YYYY` với `REPORT_VIEW` và bộ lọc tùy chọn `departmentId` |
| Thông báo | `GET /me/notifications`, `PATCH /me/notifications/{id}/read`, `PATCH /me/notifications/read-all` |

## Quy tắc nghiệp vụ đáng chú ý

- Chấm công tính ngày nghiệp vụ theo `Asia/Ho_Chi_Minh`, kiểm tra geofence và độ chính xác GPS, giới hạn tần suất và chống gửi trùng bằng `client_request_id`. Hệ thống lưu lần thử và có trạng thái `PENDING_REVIEW`.
- Duyệt hoặc hủy đơn nghỉ cập nhật ledger hạn mức trong giao dịch. Phép tính ngày nghỉ chưa có bảng ngày lễ doanh nghiệp.
- Refresh token xoay vòng. Phát hiện reuse sẽ thu hồi các phiên của nhân viên. RBAC chặn bỏ `RBAC_MANAGE` khỏi role `ADMIN`.
- Email đặt lại mật khẩu dùng token một lần, hết hạn 15 phút. Muốn gửi thư thật, bật `MAIL_ENABLED` và cấu hình `MAIL_FROM`, `APP_FRONTEND_BASE_URL` cùng các biến `SMTP_*`.
- Hồ sơ khuôn mặt yêu cầu consent, embedding lưu mã hóa. Face-service hỗ trợ đối sánh 1:1; liveness vẫn `NOT_IMPLEMENTED`.
- Cập nhật CCCD NFC yêu cầu phiên đăng nhập và cập nhật hồ sơ của chính người gọi. API kiểm tra dữ liệu nghiệp vụ và số CCCD duy nhất. Client chưa thực hiện Passive Authentication chữ ký chip.

## Kiểm thử

Chạy với PostgreSQL 18 trống, dành riêng cho test. `src/test/resources/application-test.properties` bật Flyway và seed admin test cùng địa điểm/chính sách. Cấu hình JVM và PostgreSQL theo `Asia/Ho_Chi_Minh`.

```powershell
$env:JAVA_TOOL_OPTIONS = '-Duser.timezone=Asia/Ho_Chi_Minh'
$env:TEST_DB_URL = 'jdbc:postgresql://localhost:5432/hrms_test_db'
$env:DB_USERNAME = 'hrms_user'
$env:DB_PASSWORD = '<mật khẩu DB test>'
.\mvnw.cmd -B test-compile
.\mvnw.cmd -B test
```

Bài live E2E đối sánh khuôn mặt cần `FACE_SERVICE_URL`, `FACE_SERVICE_API_KEY` và `FACE_IMAGE_PATH` trỏ tới fixture ảnh được phép dùng để test. Suite mặc định bỏ qua bài này nếu không cấu hình URL. Kết quả Surefire nằm trong `target/surefire-reports/`.

Ngày 08/12/2026, Maven đã biên dịch test và chạy trên PostgreSQL 18 trắng sau khi Flyway áp dụng V1–V16. Bộ test mặc định có 90 bài đạt, 0 lỗi và 1 bài live E2E bỏ qua theo cấu hình. Bài E2E đó chạy riêng với face-service thật và đã đạt.

Xem [hướng dẫn production](../deploy/DEPLOY.md) cho môi trường, backup và nâng cấp Flyway.
