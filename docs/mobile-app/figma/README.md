# Thiết kế Figma cho HRMS Mobile

Plugin tạo 19 màn hình Android có thể chỉnh sửa trong Figma Design, dựa trên các màn hình Flutter trong [`hrms_mobile`](../../../hrms_mobile/README.md). Bản thiết kế dùng khung tham chiếu **412 × 892**, bảng màu của Flutter, font Inter và các thành phần nút có thể tái sử dụng. Dữ liệu trên màn hình là dữ liệu minh họa.

[Xem ảnh tổng quan 19 màn hình](preview.png)

## Đưa vào Figma

1. Mở **Figma Desktop** và tạo một file **Figma Design**.
2. Chọn **Plugins → Development → Import new plugin from manifest…**.
3. Chọn file [`manifest.json`](manifest.json), rồi chạy **HRMS Mobile Design** trong **Plugins → Development**.
4. Mở trang **HRMS Mobile · Thiết kế**. Để trình diễn, chọn frame **Khởi động** và bấm **Present**. Mỗi lần chạy plugin tạo một trang thiết kế mới.

Plugin chạy cục bộ, tạo toàn bộ layer, component và liên kết prototype trong file đang mở. [Hướng dẫn nhập plugin của Figma](https://help.figma.com/hc/en-us/articles/360042786733-Create-a-classic-plugin-for-development)

## Phạm vi

| Nhóm | Màn hình |
|---|---|
| Đăng nhập và công việc hằng ngày | Khởi động, đăng nhập, trang chủ, lịch ca, lịch sử chấm công |
| Chấm công | Xác nhận Face + GPS, camera khuôn mặt, kết quả, yêu cầu điều chỉnh công |
| Nghỉ phép và hồ sơ | Số dư và lịch sử đơn, tạo đơn, hồ sơ, consent và hồ sơ khuôn mặt, camera đăng ký sinh trắc học |
| Định danh CCCD | Nhập MRZ, camera MRZ, áp thẻ NFC, kiểm tra dữ liệu, cập nhật thành công |

Prototype mô phỏng thao tác chuyển màn hình. Việc đọc GPS, camera, thẻ CCCD và lưu dữ liệu do app Android thực hiện. Camera và NFC trong thiết kế dùng khung minh họa, vùng MRZ giữ tỷ lệ khung thẻ của ứng dụng.
