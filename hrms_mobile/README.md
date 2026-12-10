# HRMS Mobile

[Thiết kế Figma và ảnh tổng quan](../docs/mobile-app/figma/README.md)

Ứng dụng Flutter dành cho nhân viên. Dùng Riverpod và GoRouter quản lý trạng thái và điều hướng, Dio gọi API, Flutter Secure Storage lưu token. Interceptor đồng bộ các yêu cầu refresh và thử lại request tối đa một lần.

## Phạm vi hiện tại

- Đăng nhập, đăng xuất, dashboard cá nhân và hồ sơ.
- Chấm công GPS, lịch sử chấm công và lịch phân ca.
- Xem hạn mức, tạo và theo dõi đơn nghỉ.
- Đồng ý xử lý sinh trắc học, đăng ký ảnh khuôn mặt và theo dõi hồ sơ.
- Cập nhật thông tin CCCD gắn chip từ màn hình hồ sơ bằng camera và NFC trên Android.

## Chạy trên Android

CI dùng Flutter 3.35.7. Cần Android SDK, thiết bị hoặc emulator và API đang chạy. `API_BASE_URL` phải có hậu tố `/api`. Android emulator mặc định dùng `http://10.0.2.2:8080/api`. Khi chạy API bằng Compose profile `full`, cổng host mặc định là 8081.

```sh
flutter pub get
flutter run --dart-define=API_BASE_URL=http://10.0.2.2:8081/api
```

Trên Samsung Galaxy S24 Ultra kết nối qua USB, có thể chuyển tiếp cổng từ thiết bị về máy tính để dùng cấu hình loopback của Compose.

```sh
adb devices
adb reverse tcp:8081 tcp:8081
flutter run --dart-define=API_BASE_URL=http://127.0.0.1:8081/api
```

Nếu kết nối qua Wi-Fi, dùng IP LAN của máy chạy API và đặt `DEV_BIND_ADDRESS=0.0.0.0` cho Compose dev. Cấu hình HTTP rõ chỉ được bật trong Android debug. Bản phát hành cần HTTPS và cấu hình khóa ký riêng.

## CCCD NFC

Từ Hồ sơ, mở luồng quét CCCD và căn ba dòng MRZ vào vùng dưới của khung thẻ. Camera và ML Kit quét liên tục, kiểm tra check digit trước khi chuyển sang NFC. Có thể bật đèn, chạm lấy nét, chụp thủ công hoặc nhập tay khi khó đọc. Android đọc chip qua IsoDep và JMRTD, thử PACE rồi BAC theo dữ liệu thẻ, đọc DG1 và DG13 khi có thể. Người dùng kiểm tra bản xem trước rồi lưu qua `POST /api/me/identity/nfc`.

NFC hiện chỉ có native bridge Android. Luồng hiện chưa xác minh chữ ký dữ liệu chip bằng Passive Authentication. Nghiệm thu phần cứng cần điện thoại hỗ trợ NFC, thẻ thật và sự đồng ý của chủ thẻ.

## Kiểm thử

```sh
flutter analyze
flutter test
flutter build apk --debug
```

Bộ test bao gồm smoke widget, chuẩn hóa và phân tích MRZ, cũng như ba kịch bản refresh token trong Dio. APK debug nằm ở `build/app/outputs/flutter-apk/app-debug.apk`. Xem thêm [kế hoạch kiểm thử](../docs/mobile-app/08-mobile-test-plan.md).

Ngày 08/12/2026, `flutter analyze` không phát hiện lỗi, 17/17 test đạt và build APK debug thành công. NFC, camera và GPS trên thiết bị thật chưa được kiểm thử trong lần này.
