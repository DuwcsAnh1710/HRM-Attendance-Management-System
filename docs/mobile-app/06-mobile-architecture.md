# 06 – Kiến Trúc Flutter Mobile App & Tích Hợp Hệ Thống

## 1. Cấu trúc thư mục Flutter (Feature-First Clean Architecture)

```text
lib/
  core/
    config/          # EnvConfig (dev/staging/prod baseUrl, timeouts)
    constants/       # API endpoints, error codes, storage keys
    network/         # Dio client, AuthInterceptor, Retry/Idempotency, TLS config
    auth/            # SessionManager, TokenRefreshCoordinator
    storage/         # SecureStorageService (Keychain / Keystore)
    permissions/     # PermissionService (Camera, Location, Settings redirect)
    camera/          # CameraController wrapper, image compression/orientation fix
    location/        # Geolocator wrapper, accuracy check
    error/           # AppFailure, mapping từ ApiResponse.code (1001..1062)
    utils/           # Date/Time formatter (Asia/Ho_Chi_Minh), UUID v4 generator

  features/
    login/           # Splash, Login UI, AuthNotifier
    dashboard/       # Employee Dashboard, Today Attendance Card, Quick Actions
    biometric/       # Consent UI, Face Enrollment Camera, Profile Status
    attendance/      # Check-in/out flow, Face Verification Camera, History, Adjustments
    shifts/          # My Schedule (tuần/tháng, ca qua ngày)
    leave/           # Leave Balances, Leave Types, Leave Requests, Cancel
    profile/         # Profile info, Change Password, Settings, Logout

  shared/
    widgets/         # Loading overlay, Error banner, Permission dialog, Status badge
    models/          # ApiResponse<T>, PageResponse<T>, BootstrapModels

  app.dart           # MaterialApp.router, Theme, Global Listener (401 redirect)
  main.dart          # Entry point, ProviderScope / BlocProvider
```

---

## 2. Lựa chọn Công nghệ & Khả năng tương thích Android / iOS

| Thành phần | Lựa chọn đề xuất | Lý do lựa chọn & Tương thích Android / iOS |
|---|---|---|
| **State Management** | **Riverpod (`flutter_riverpod`)** | An toàn compile-time, dễ quản lý async state (`AsyncValue`), dễ test unit/widget không phụ thuộc `BuildContext`, hỗ trợ tốt cho luồng auth + bootstrap toàn cục. |
| **Navigation** | **go_router** | Hỗ trợ declarative routing, `redirect` guard khi chưa đăng nhập hoặc bị `401` / `INACTIVE`, deep-link sẵn sàng cho giai đoạn sau. |
| **HTTP Client** | **Dio** | Hỗ trợ `Interceptor` (tự động gắn `Bearer JWT`, xử lý `401` tập trung, multipart upload ảnh), timeout rõ ràng, cancel token. |
| **Secure Storage** | **flutter_secure_storage** | Dùng **Android Keystore** (Android) và **iOS Keychain** (iOS) — không lưu plaintext như `SharedPreferences`. |
| **Camera** | **camera** | Kiểm soát trực tiếp camera trước (`CameraLensDirection.front`), độ phân giải vừa đủ (720p) để gửi ảnh nhanh và giữ chất lượng cho Face Recognition. |
| **GPS / Location** | **geolocator** | Hỗ trợ `LocationAccuracy.high`, trả về `latitude`, `longitude`, `accuracy` (mét) khớp với `PunchRequest` của Spring Boot; xử lý kiểm tra dịch vụ vị trí đang bật/tắt trên cả Android & iOS. |
| **Permissions** | **permission_handler** | Quản lý thống nhất quyền Camera & Location, phát hiện trạng thái `permanentlyDenied` để mở `openAppSettings()` trên cả Android và iOS. |
| **UUID** | **uuid** | Sinh `clientRequestId` (UUID v4) cho mỗi thao tác Check-in / Check-out để tận dụng idempotency của `checkin_attempts`. |

---

## 3. Yêu cầu cấu hình riêng cho Android & iOS

| Khía cạnh | Android | iOS |
|---|---|---|
| **Camera Permission** | `AndroidManifest.xml`: `<uses-permission android:name="android.permission.CAMERA"/>` | `Info.plist`: `NSCameraUsageDescription` (mô tả rõ mục đích chấm công khuôn mặt). |
| **Location Permission** | `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` (không xin `ACCESS_BACKGROUND_LOCATION` vì chỉ lấy vị trí lúc chấm công). | `Info.plist`: `NSLocationWhenInUseUsageDescription`. |
| **Internet & HTTPS** | `INTERNET` permission; tắt `usesCleartextTraffic` ở bản release (`network_security_config.xml` chỉ cho phép HTTPS). | App Transport Security (ATS) mặc định bắt buộc HTTPS. |
| **Secure Storage** | Tắt `android:allowBackup="false"` hoặc loại trừ file EncryptedSharedPreferences khỏi Auto Backup. | Keychain mặc định không đồng bộ iCloud khi dùng `first_unlock_this_device`. |
| **App Lifecycle** | Xử lý giải phóng `CameraController` trong `didChangeAppLifecycleState` (`inactive`/`paused`) và khởi tạo lại khi `resumed`. | Tương tự Android để tránh crash camera khi app xuống nền hoặc có cuộc gọi đến. |
| **Push Notification (Giai đoạn sau)** | Firebase Cloud Messaging (FCM) + `POST_NOTIFICATIONS` (Android 13+). | APNs + Background Modes (`remote-notification`). |

---

## 4. Kiến trúc Tích hợp & Luồng Dữ Liệu Tổng Thể

```text
[Flutter Mobile App]
   │  HTTPS + Bearer JWT + Ảnh khuôn mặt + GPS + clientRequestId
   ▼
[Spring Boot Backend (hrms-api)]
   ├── Auth & RBAC (SecurityConfig, JWT sub -> employeeId)
   ├── Eligibility & Shift & Policy Evaluation
   ├── GPS Haversine Verification
   ├── Biometric Crypto (AES-256-GCM decrypt stored embedding)
   │      │
   │      │  Internal HTTPS/mTLS (Ảnh + Reference Embedding / Verify Request)
   │      ▼
   │  [Python Face Service (M5.2)] ──> Face Detection, Quality, Liveness, Embedding/Score
   │      │
   │      ▼
   └── Final Decision ──> [PostgreSQL] (attendance, checkin_attempts, attendance_events)
```

**Ràng buộc kiến trúc bắt buộc:**
1. Mobile App **không bao giờ** kết nối trực tiếp PostgreSQL.
2. Mobile App **không bao giờ** gọi trực tiếp Python Face Service.
3. Python Face Service **không bao giờ** tự ghi dữ liệu chấm công vào PostgreSQL; toàn bộ giao dịch DB do Spring Boot quản lý.
4. Không lưu ảnh khuôn mặt vào thư viện ảnh thiết bị; xóa file ảnh tạm ngay sau khi nhận phản hồi từ API.
