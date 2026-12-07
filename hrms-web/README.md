# HRMS Web Frontend (`hrms-web`)

Giao diện web React + Vite cho hệ thống **HRM & Attendance Management System (MVP)**, xây dựng theo bản thiết kế Figma và kết nối tới backend `hrms-api`.

## 1. Yêu cầu môi trường

- Node.js >= 20 (đã kiểm thử với Node `v24.21.0`)
- Backend `hrms-api` đang chạy (mặc định `http://localhost:8081` trong cấu hình local hiện tại) hoặc bật chế độ mock `VITE_USE_MOCK=true`.

## 2. Biến môi trường

Sao chép `.env.example` thành `.env`:

```env
VITE_API_BASE_URL=http://localhost:8081
VITE_USE_MOCK=false
```

- `VITE_API_BASE_URL`: Địa chỉ gốc của `hrms-api` (không kèm `/api`). Vite dev server proxy mọi request `/api/*` tới địa chỉ này để xử lý CORS ở môi trường dev.
- `VITE_USE_MOCK`: Đặt `true` để dùng dữ liệu mẫu trong `src/mocks/` cho các luồng chưa có API hoặc để demo đủ 4 vai trò (`admin@hrm.vn`, `hr@hrm.vn`, `manager@hrm.vn`, `employee@hrm.vn` với mật khẩu ≥ 8 ký tự). Đặt `false` để gọi API thật từ `hrms-api`.

## 3. Lệnh chạy

> Trên Windows PowerShell có chính sách chặn `npm.ps1`, dùng `npm.cmd`:

```powershell
cd hrms-web
npm.cmd install
npm.cmd run dev     # Chạy dev server tại http://localhost:5173
npm.cmd run lint    # Kiểm tra ESLint
npm.cmd run build   # Build production vào dist/
```

Tài khoản Admin khởi tạo ở môi trường local (`hrms-api`): `admin@hrms.local` / `Admin@12345`.

## 4. Cấu trúc thư mục

```text
hrms-web/
├── .env.example
├── index.html
├── package.json
├── vite.config.js          # Cấu hình proxy /api -> VITE_API_BASE_URL
├── README.md
├── API_GAPS.md             # Danh sách khoảng trống & lệch hợp đồng API
└── src/
    ├── api/                # Axios client, interceptor JWT/401, error mapper, services
    ├── assets/             # Logo gốc tải từ Figma (logo-hrm.png)
    ├── auth/               # AuthContext, useAuth, RequireAuth, RequirePermission
    ├── components/
    │   ├── layout/         # AppLayout (sidebar 224px, topbar, mobile drawer)
    │   └── ui/             # Button, Input/Select/Textarea, Badge, Table, Modal, StateBlocks, Icon
    ├── config/             # Biến môi trường runtime
    ├── mocks/              # Dữ liệu & service mẫu (chỉ bật khi VITE_USE_MOCK=true)
    ├── pages/              # Toàn bộ màn hình theo Figma (Login, Dashboard, Employees, Org, Attendance, Leave, Accounts, Permissions, Profile, 403/404/Expired)
    ├── styles/             # tokens.css (Figma CSS variables) & global.css
    └── utils/              # Định dạng ngày giờ vi-VN (Asia/Ho_Chi_Minh)
```
