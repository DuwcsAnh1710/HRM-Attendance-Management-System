# HRMS Web

Cổng web React 19 và Vite 6 cho Admin, HR, Manager và Employee. React Router quản lý route, auth context quản lý phiên và Axios gọi API. Interceptor xử lý refresh token xoay vòng bằng một lần refresh dùng chung cho các request đồng thời.

## Phạm vi hiện tại

| Nhóm | Màn hình chính |
|---|---|
| Cá nhân | Dashboard, hồ sơ, chấm công, lịch sử và đơn nghỉ |
| Nhân sự | Nhân viên, phòng ban, chức vụ, ca làm, phân ca, hạn mức phép |
| Quản lý | Duyệt nghỉ và điều chỉnh công, xuất CSV, địa điểm, chính sách, thiết bị và sinh trắc học |
| Hệ thống | Tài khoản, ma trận quyền, đăng nhập, quên và đặt lại mật khẩu |
| Thông báo | Chuông trên Header, số chưa đọc, đánh dấu từng mục hoặc tất cả và điều hướng theo nội dung liên quan |

Quyền hiển thị route và thao tác dựa trên quyền của phiên đăng nhập. Backend thực thi RBAC cho các API.

## Development

Dùng Node.js 24 như CI. Sao chép `.env.example` thành `.env` trong `hrms-web` nếu chạy Vite trực tiếp. `VITE_API_BASE_URL=http://localhost:8081` là đích proxy ở dev, bỏ hậu tố `/api` tại đây. Browser gọi `/api/*` qua Vite. Để `VITE_USE_MOCK=false` khi tích hợp API. Chế độ mock phục vụ demo cục bộ và không đại diện toàn bộ chức năng backend.

```powershell
npm.cmd ci
npm.cmd run dev
```

Vite mặc định tại `http://localhost:5173`. Khi dùng Compose profile `full` từ thư mục gốc, Vite tự dùng API nội bộ và bật tải lại khi mã nguồn thay đổi. Để có tài khoản và dữ liệu thật dùng cho demo, xem [hướng dẫn dev-seed](dev-seed/README.md).

## Kiểm thử và build

```powershell
$env:VITE_USE_MOCK = 'false'
npm.cmd run lint
npm.cmd run build
```

`dist/` chứa bản build. Khi phục vụ qua Nginx cùng API, dùng `VITE_API_BASE_URL=/api`. Khi deploy riêng frontend, đặt URL API công khai **kèm** `/api` trước lúc build, ví dụ `https://api.example.com/api`, và thêm origin frontend vào CORS của backend. Các lệnh publish và cách cấu hình SPA nằm trong [hướng dẫn production](../deploy/DEPLOY.md).

Ngày 08/12/2026, lint và build trên Node 24 đều đạt. Vite báo một bundle JS lớn hơn 500 kB. Kiểm tra qua Compose xác nhận Vite phục vụ `/login`, `/forgot-password` và `/reset-password`, đồng thời proxy API health trả `UP`.

Các phần chính nằm tại `src/api/`, `src/auth/`, `src/components/`, `src/pages/` và `src/config/`. Cấu hình định tuyến nằm ở `src/App.jsx`.
