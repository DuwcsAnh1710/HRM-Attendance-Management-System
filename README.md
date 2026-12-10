# HRM & Attendance Management System

Dự án học thuật về quản lý nhân sự, chấm công và nghỉ phép. Hệ thống gồm cổng web cho Admin, HR, Manager và Employee, ứng dụng Flutter cho nhân viên, API dùng chung và dịch vụ đối sánh khuôn mặt nội bộ.

## Kiến trúc và thành phần

```mermaid
flowchart LR
    Staff["Admin · HR · Manager · Nhân viên"] --> Web["hrms-web · React"]
    Employee["Nhân viên"] --> App["hrms_mobile · Flutter"]
    Web -->|"REST /api · qua proxy khi triển khai cùng API"| Api["hrms-api · Spring Boot"]
    App -->|"REST /api · JWT"| Api
    Api -->|"JPA · Flyway V1–V16"| Db[("PostgreSQL 18")]
    Api -->|"HTTP · X-API-Key"| Face["face-service · FastAPI"]
    Api -->|"Khi bật gửi thư"| Smtp["SMTP"]
```

| Thành phần                             | Công nghệ                                     | Trách nhiệm                                                                                 |
| -------------------------------------- | --------------------------------------------- | ------------------------------------------------------------------------------------------- |
| [hrms-api](hrms-api/README.md)         | Java 21, Spring Boot 4, PostgreSQL 18, Flyway | Nghiệp vụ, RBAC, phiên đăng nhập, dữ liệu nhân sự và điều phối sinh trắc học                |
| [hrms-web](hrms-web/README.md)         | React 19, Vite 6, Axios                       | Cổng quản trị và chức năng cá nhân                                                          |
| [hrms_mobile](hrms_mobile/README.md)   | Flutter, Dart, Riverpod, Dio, Kotlin          | Chấm công GPS, ca làm, nghỉ phép, sinh trắc học và cập nhật hồ sơ qua CCCD NFC trên Android |
| [face-service](face-service/README.md) | Python 3.11, FastAPI, OpenCV                  | Tạo embedding và đối sánh khuôn mặt 1:1                                                     |

Web phục vụ cả nghiệp vụ quản lý và cá nhân. Mobile tập trung vào thao tác của nhân viên trên thiết bị, trong đó camera, GPS và NFC hỗ trợ các luồng hiện trường. Thời gian nghiệp vụ dùng `Asia/Ho_Chi_Minh`.

## Chức năng hiện có

- **Nhân sự và tổ chức** — hồ sơ nhân viên, phòng ban, chức vụ, quản lý phụ trách, dashboard cá nhân và quản trị.
- **Chấm công** — ca làm, phân ca, vị trí, chính sách GPS/geofence, lịch sử chấm công, lần thử thất bại và duyệt điều chỉnh. API hỗ trợ xuất CSV UTF-8 BOM theo tháng.
- **Nghỉ phép** — loại phép, hạn mức, đơn nghỉ, duyệt hoặc từ chối và xuất CSV theo năm.
- **Quản trị** — tài khoản, RBAC, cập nhật quyền theo role, khóa hoặc thu hồi thiết bị, quản lý consent và hồ sơ khuôn mặt.
- **Phiên và thông báo** — JWT, refresh token xoay vòng, audit quản trị, đặt lại mật khẩu qua email, thông báo trong web và đánh dấu đã đọc.
- **Mobile và định danh** — quét MRZ tự động hoặc nhập tay, đọc DG1 và dữ liệu DG13 hỗ trợ bằng NFC trên Android, xem lại trước khi gửi cập nhật hồ sơ.

Chấm công sinh trắc học dùng đối sánh 1:1. Liveness vẫn ở trạng thái `NOT_IMPLEMENTED`. Trạng thái định danh NFC phản ánh việc API đã chấp nhận dữ liệu ứng dụng gửi sau khi đối chiếu hồ sơ. Xác minh chữ ký dữ liệu chip bằng Passive Authentication chưa được triển khai.

## Sơ đồ nghiệp vụ

| Luồng | Sơ đồ |
| --- | --- |
| Đăng nhập và làm mới phiên khi access token hết hạn | [Tuần tự xác thực](docs/system-flows.md#1-tuần-tự-đăng-nhập-và-làm-mới-phiên) |
| Check-in theo chính sách GPS và khuôn mặt | [Tuần tự chấm công](docs/system-flows.md#2-tuần-tự-chấm-công-face--gps) |
| Cập nhật CCCD từ quét MRZ đến lưu hồ sơ | [Hoạt động CCCD NFC](docs/system-flows.md#3-hoạt-động-cập-nhật-cccd-qua-nfc) |
| Gửi đơn, duyệt, từ chối và hủy nghỉ phép | [Hoạt động nghỉ phép](docs/system-flows.md#4-hoạt-động-xử-lý-đơn-nghỉ-phép) |

## Chạy development

Từ thư mục gốc, sao chép `.env.example` thành `.env`. Điền `POSTGRES_PASSWORD`, `FACE_API_KEY`, `JWT_SECRET` và `BIOMETRIC_ENC_KEY`. Nếu cần đăng nhập trên DB mới, điền `FLYWAY_ADMIN_EMAIL` và BCrypt `FLYWAY_ADMIN_PASSWORD_HASH` trước lần migrate đầu tiên. Tải model ONNX theo README của face-service.

```sh
docker compose --profile full up -d --build
docker compose --profile full ps
```

- Web tại `http://localhost:5173`. API tại `http://localhost:8081/api`. Kiểm tra bằng `GET /api/actuator/health`.
- `docker compose up -d` khởi động PostgreSQL và face-service. Trên Windows, [`start-dev.ps1`](start-dev.ps1) dùng PostgreSQL trong Docker và khởi động Spring Boot cùng Vite trên host.
- Với Android emulator hoặc thiết bị thật, truyền `API_BASE_URL` cho Flutter. Cách dùng `adb reverse` và chọn cổng nằm trong [hướng dẫn HRMS Mobile](hrms_mobile/README.md).
- Dùng [bộ dữ liệu demo](hrms-web/dev-seed/README.md) trên môi trường local riêng khi cần trình diễn nhiều vai trò.

## Triển khai production

Compose production dùng Nginx làm cổng web và reverse proxy. Dùng `db,web,face` cho VPS chạy trọn bộ, thêm `tunnel` cho Cloudflare Tunnel. Hybrid dùng profile `web` cùng PostgreSQL và face-service từ xa. Khi web triển khai riêng trên Cloudflare Pages, cấu hình URL API ở lúc build và CORS ở backend. [Hướng dẫn deploy và backup](deploy/DEPLOY.md)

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

Ngày 09/12/2026, APK debug đã mở trên S24 Ultra và điện thoại gọi được API qua USB. Bản ghi dev xác nhận có lượt GPS thành công. Log NFC ghi nhận thiết bị tiến tới PACE, sau đó có cảnh báo JMRTD. Chưa có bằng chứng hoàn tất đọc và lưu CCCD hoặc chấm công Face + GPS trên máy thật trong lần thử đó.

Lần kiểm tra cấu hình production sau khi tách profile `face` xác nhận Compose hợp lệ ở chế độ đầy đủ và Hybrid. Wrangler Pages local trả HTTP 200 cho route đặt lại mật khẩu, giữ query `token` và phục vụ đúng các asset của Vite. Lần kiểm tra này chưa xác nhận Tunnel, SMTP hoặc triển khai hosted.

- [Kiến trúc và báo cáo sinh trắc học M5.2](docs/m5.2/11-implementation-report.md)
- [Yêu cầu mobile](docs/mobile-app/03-mobile-functional-requirements.md) và [kế hoạch kiểm thử mobile](docs/mobile-app/08-mobile-test-plan.md)
- [Thiết kế Figma và prototype 19 màn hình mobile](docs/mobile-app/figma/README.md)
- [ERD PostgreSQL](hrms-api/HRMS_ERD_PostgreSQL_3.0.mmd) và [chuỗi Flyway đang dùng](hrms-api/src/main/resources/db/migration/)

## Tác giả

- **LE DUC ANH** · Sinh viên Công nghệ thông tin, Trường Đại học Giao thông Vận tải TP.HCM (UTH) · GitHub `DuwcsAnh1710`
- **TRAN VI AN** · Sinh viên Công nghệ thông tin, Trường Đại học Giao thông Vận tải TP.HCM (UTH) · GitHub `ViAn-Monsieur`
