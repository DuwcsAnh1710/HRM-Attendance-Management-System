# HRM & Attendance Management System

Dự án học thuật về quản lý nhân sự, chấm công và nghỉ phép. Hệ thống gồm cổng web cho Admin, HR, Manager và Employee, ứng dụng Flutter cho nhân viên, API dùng chung và dịch vụ đối sánh khuôn mặt nội bộ.

## Thành phần

| Thành phần                             | Công nghệ                                     | Trách nhiệm                                                                                 |
| -------------------------------------- | --------------------------------------------- | ------------------------------------------------------------------------------------------- |
| [hrms-api](hrms-api/README.md)         | Java 21, Spring Boot 4, PostgreSQL 18, Flyway | Nghiệp vụ, RBAC, phiên đăng nhập, dữ liệu nhân sự và điều phối sinh trắc học                |
| [hrms-web](hrms-web/README.md)         | React 19, Vite 6, Axios                       | Cổng quản trị và chức năng cá nhân                                                          |
| [hrms_mobile](hrms_mobile/README.md)   | Flutter, Dart, Riverpod, Dio, Kotlin          | Chấm công GPS, ca làm, nghỉ phép, sinh trắc học và cập nhật hồ sơ qua CCCD NFC trên Android |
| [face-service](face-service/README.md) | Python 3.11, FastAPI, OpenCV                  | Tạo embedding và đối sánh khuôn mặt 1:1                                                     |

Web và mobile gọi API dưới `/api`. API lưu dữ liệu nghiệp vụ trong PostgreSQL và gọi face-service qua HTTP nội bộ với khóa dịch vụ. Flyway quản lý schema từ V1 đến V16. Thời gian nghiệp vụ dùng `Asia/Ho_Chi_Minh`.

## Chức năng hiện có

- **Nhân sự và tổ chức** — hồ sơ nhân viên, phòng ban, chức vụ, quản lý phụ trách, dashboard cá nhân và quản trị.
- **Chấm công** — ca làm, phân ca, vị trí, chính sách GPS/geofence, lịch sử chấm công, lần thử thất bại và duyệt điều chỉnh. API hỗ trợ xuất CSV UTF-8 BOM theo tháng.
- **Nghỉ phép** — loại phép, hạn mức, đơn nghỉ, duyệt hoặc từ chối và xuất CSV theo năm.
- **Quản trị** — tài khoản, RBAC, cập nhật quyền theo role, khóa hoặc thu hồi thiết bị, quản lý consent và hồ sơ khuôn mặt.
- **Phiên và thông báo** — JWT, refresh token xoay vòng, audit quản trị, đặt lại mật khẩu qua email, thông báo trong web và đánh dấu đã đọc.
- **Mobile và định danh** — quét MRZ tự động hoặc nhập tay, đọc DG1 và dữ liệu DG13 hỗ trợ bằng NFC trên Android, xem lại trước khi gửi cập nhật hồ sơ.

Chấm công sinh trắc học có đối sánh 1:1. Kiểm tra liveness vẫn ở trạng thái `NOT_IMPLEMENTED`; yêu cầu bắt buộc liveness sẽ chưa qua xác minh. Trạng thái định danh NFC hiện dựa trên dữ liệu ứng dụng gửi và kiểm tra nghiệp vụ của API. Luồng đọc chip chưa thực hiện xác minh chữ ký tài liệu qua Passive Authentication. Các kịch bản NFC, camera và GPS trên máy thật cần được nghiệm thu riêng.

## Chạy development

Từ thư mục gốc, sao chép `.env.example` thành `.env`. Điền `POSTGRES_PASSWORD`, `FACE_API_KEY`, `JWT_SECRET` và `BIOMETRIC_ENC_KEY`. Nếu cần đăng nhập trên DB mới, điền `FLYWAY_ADMIN_EMAIL` và BCrypt `FLYWAY_ADMIN_PASSWORD_HASH` trước lần migrate đầu tiên. Tải model ONNX theo README của face-service.

```sh
docker compose --profile full up -d --build
docker compose --profile full ps
```

- Web tại `http://localhost:5173`. API tại `http://localhost:8081/api`, health tại `/api/actuator/health`.
- `docker compose up -d` khởi động riêng PostgreSQL và face-service. Có thể chạy Java và Vite trên host theo README từng thành phần.
- Dùng [bộ dữ liệu demo](hrms-web/dev-seed/README.md) trên môi trường local riêng khi cần trình diễn nhiều vai trò.
- Xem [hướng dẫn production](deploy/DEPLOY.md) cho VPS, Coolify, PaaS tách dịch vụ, Cloudflare Tunnel, hybrid và backup. Web dùng Nginx, còn Compose development dùng Vite.

## Kiểm thử và tài liệu báo cáo

[GitHub Actions](.github/workflows/ci.yml) kiểm thử API trên PostgreSQL 18 tạo schema bằng Flyway, lint và build web với API thật, chạy pytest cho face-service, rồi analyze và test mobile. README từng thành phần có lệnh tái hiện và điều kiện cho các kịch bản tích hợp.

### Mốc kiểm chứng ngày 08/12/2026

| Thành phần           | Kết quả                                                                                                                                                                                                                       |
| -------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| API và PostgreSQL 18 | Flyway áp dụng đủ V1–V16 trên DB trắng. Maven biên dịch test thành công. Suite mặc định có 90 bài đạt, 0 lỗi và 1 bài live E2E bỏ qua theo cấu hình.                                                                          |
| Live E2E khuôn mặt   | Bài còn lại đạt trong lần chạy riêng qua Spring Boot, face-service và PostgreSQL. Ảnh kiểm thử lấy từ [bộ dữ liệu công khai scikit-image](https://scikit-image.org/docs/0.22.x/api/skimage.data.html#skimage.data.astronaut). |
| Web                  | ESLint và Vite build thành công trên Node 24 với `VITE_USE_MOCK=false`. Vite báo bundle JS lớn hơn 500 kB. Compose development phục vụ được ba route công khai và proxy API health trả `UP`.                                  |
| Face-service         | Pytest đạt 7/7, gồm bài nạp model ONNX thật.                                                                                                                                                                                  |
| Mobile               | `flutter analyze` không phát hiện lỗi, 17/17 test đạt và build APK debug thành công.                                                                                                                                          |
| Docker Compose       | Cấu hình development và các profile production `db`, `web`, `tunnel` đều hợp lệ.                                                                                                                                              |
| Dữ liệu demo         | Tạo đủ 13 tài khoản, chạy duyệt nghỉ, điều chỉnh công, check-in và ghi nhận hai lỗi GPS trên DB riêng.                                                                                                                        |

Mốc này chưa bao gồm kiểm thử NFC, camera và GPS trên thiết bị thật, gửi email qua SMTP thật hoặc deploy trên nền tảng hosted.

- [Kiến trúc và báo cáo sinh trắc học M5.2](docs/m5.2/11-implementation-report.md)
- [Yêu cầu mobile](docs/mobile-app/03-mobile-functional-requirements.md) và [kế hoạch kiểm thử mobile](docs/mobile-app/08-mobile-test-plan.md)
- [ERD PostgreSQL](hrms-api/HRMS_ERD_PostgreSQL_3.0.mmd) và [chuỗi Flyway đang dùng](hrms-api/src/main/resources/db/migration/)

## Tác giả

- **LE DUC ANH** · Sinh viên Công nghệ thông tin, Trường Đại học Giao thông Vận tải TP.HCM (UTH) · GitHub `DuwcsAnh1710`
- **TRAN VI AN** · Sinh viên Công nghệ thông tin, Trường Đại học Giao thông Vận tải TP.HCM (UTH) · GitHub `ViAn-Monsieur`
