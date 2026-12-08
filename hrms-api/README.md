# HRMS API

Backend cho hệ thống quản lý nhân sự & chấm công theo **HRMS Physical ERD 3.0** (27 bảng).

## Stack

- Java 21 / Spring Boot 4
- Spring Data JPA / Spring Security (JWT + RBAC theo permission code)
- PostgreSQL 18 (Docker: `hrms-postgres`)
- Flyway migrations (V1–V16, `ddl-auto=validate`)
- springdoc-openapi (Swagger UI, bearer JWT)

## Setup

1. Copy `.env.example` → `.env`, thay secrets. Biến bắt buộc:
   `DB_PASSWORD`, `JWT_SECRET` (≥64 bytes), `BIOMETRIC_ENC_KEY` (base64 32-byte),
   `BIOMETRIC_KEY_VERSION` (mặc định v1), tùy chọn `FACE_SERVICE_URL` (M5.2, để trống = placeholder).
   Admin seed đầu tiên: dùng Flyway placeholders `admin_email` / `admin_password_hash` (BCrypt) khi chạy V4 trên DB mới.
2. Start PostgreSQL: `docker start hrms-postgres` (hoặc `docker compose up -d`)
3. Build: `mvnw.cmd clean package -DskipTests`
4. Run: `mvnw.cmd spring-boot:run`
   - **VM options bắt buộc**: `-Duser.timezone=Asia/Ho_Chi_Minh` (JDK map sai timezone JDBC nếu thiếu)

Context path: `/api` — Swagger: `http://localhost:8080/api/swagger-ui.html`

## Modules & endpoints chính

| Module     | Endpoint                                                                                                                                      |
| ---------- | --------------------------------------------------------------------------------------------------------------------------------------------- |
| Auth       | `POST /auth/log-in` `POST /auth/introspect` `POST /auth/log-out` `GET /auth/me` `POST /auth/change-password`                                  |
| HR Core    | `/departments` `/positions` `/employees` (CRUD + search + pagination, RBAC theo permission)                                                   |
| Shift      | `/shifts` `/shift-assignments` `/shift-schedule` `/me/schedule`                                                                               |
| Attendance | `/attendance/status` `/attendance/check-in` `/attendance/check-out` `/attendance/attempts` `/attendance/history` `/attendance-adjustments/**` |
| Biometric  | `/biometric/consent` `/biometric/enroll` `/biometric/profile/{id}/revoke` `/biometric/profile/{id}/purge`                                     |
| Leave      | `/leave-types` `/leave-requests/**` `/leave-balances/**`                                                                                      |
| Dashboards | `/dashboards/me` `/dashboards/manager` `/dashboards/hr`                                                                                       |

## Business rules đáng chú ý (ERD 3.0 §8)

- Timezone: lưu UTC (`timestamptz`), business day/shift tính theo `Asia/Ho_Chi_Minh`; ca qua đêm dùng work_date = ngày bắt đầu ca.
- Punch: GPS xác minh server-side (accuracy + Haversine geofence theo policy), idempotency theo `client_request_id` (UNIQUE), rate-limit 30s/employee, mọi lần thử đều ghi `checkin_attempts`, event chỉ tạo khi hợp lệ.
- Face: embedding mã hóa AES-256-GCM (nonce random/ lần), key từ env, không lưu/log plaintext; M5.1 placeholder `NOT_IMPLEMENTED` — punch yêu cầu face sẽ bị từ chối.
- Leave: không trừ phép khi submit; USAGE/REFUND ledger append-only; balance + ledger cùng transaction; **giới hạn: total_days chưa loại ngày lễ doanh nghiệp (ERD 3.0 không có bảng holidays, chờ 3.1 — extension point `HolidayCalendarProvider`)**.

## Database / Flyway

- `ddl-auto=validate` — Hibernate chỉ validate; mọi thay đổi schema qua Flyway (V1–V16).
- Backup trước mỗi migration phase trong `backups/` (pg_dump custom format).

### Chạy test cục bộ

Tạo một database PostgreSQL trống dành riêng cho test. Profile `test` mặc định dùng
`hrms_test_db` trên cổng 5432. Nếu database test cũ từng được dựng thủ công,
hãy dùng database mới và đặt `TEST_DB_URL` trỏ đến database đó.

```powershell
$env:TEST_DB_URL = 'jdbc:postgresql://localhost:5432/hrms_test_flyway'
$env:JAVA_TOOL_OPTIONS = '-Duser.timezone=Asia/Ho_Chi_Minh'
.\mvnw.cmd -B test
```

Flyway tạo schema và seed admin test cùng cấu hình chấm công từ V4 và V6.
Đặt `DB_USERNAME` và `DB_PASSWORD` nếu thông tin kết nối khác cấu hình cục bộ.

### Phiên đăng nhập và audit quản trị

- `POST /api/auth/log-in` giữ `result.token` và thêm `result.refreshToken` cùng `result.refreshTokenExpiresAt`.
- `POST /api/auth/refresh` nhận `{"refreshToken":"..."}` và cấp cặp token mới. Client cần lưu token mới sau mỗi lần refresh và tuần tự hóa các lần gọi refresh của cùng một phiên. `APP_JWT_REFRESH_EXPIRATION` đặt hạn refresh tính bằng mili giây, mặc định `604800000` (7 ngày).
- `POST /api/auth/log-out` và alias `/api/auth/logout` chấp nhận cùng JSON tùy chọn để thu hồi refresh token của tài khoản đang đăng xuất.
- `GET /api/admin/audit-logs` hỗ trợ `page`, `size`, `action`, `actorEmployeeId`, `targetType`, `fromDate` và `toDate`. Hai mốc ngày dùng `YYYY-MM-DD`, tính theo `Asia/Ho_Chi_Minh` và bao gồm cả ngày cuối.

### Khôi phục mật khẩu và thông báo

- `POST /api/auth/forgot-password` nhận `{"email":"..."}`. Email có liên kết `/reset-password?token=...` trên frontend. Token có hiệu lực 15 phút và dùng được một lần.
- `POST /api/auth/reset-password` nhận `{"token":"...","newPassword":"..."}`. Đổi mật khẩu thành công sẽ thu hồi refresh token và vô hiệu các access token được cấp trước đó.
- `GET /api/me/notifications` nhận `unreadOnly`, `page`, `size` và trả `content`, `unreadCount`, `totalElements`. Đánh dấu đã đọc qua `PATCH /api/me/notifications/{id}/read` hoặc `PATCH /api/me/notifications/read-all`.
- SMTP mặc định chạy log-only. Để bật gửi thật, đặt `MAIL_ENABLED=true`, `MAIL_FROM`, `APP_FRONTEND_BASE_URL`, `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`, `SMTP_AUTH` và `SMTP_STARTTLS` theo SMTP của môi trường. Các tác vụ gửi email chạy sau khi giao dịch đã commit.

## Secrets

Không commit `.env`. JWT secret ≥64 bytes; mật khẩu admin BCrypt cost 10; `API_DOCS_ENABLED=false` để tắt Swagger ở production (prod-guard springdoc).
