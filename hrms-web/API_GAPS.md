# API Gaps — Đối chiếu Figma MVP ↔ `hrms-api`

Tài liệu này ghi nhận đối chiếu giữa bản thiết kế Figma MVP và mã nguồn thực tế trong `hrms-api/` sau khi triển khai **Nhóm 1** (bổ sung API/DTO không thay đổi schema DB).

## Đã giải quyết trong Nhóm 1 (dữ liệu thật `VITE_USE_MOCK=false` hoạt động đầy đủ)

| # | Màn hình Figma | Endpoint đã bổ sung / mở rộng | Kết quả trên `hrms-web` |
|---|---|---|---|
| 1 | `attendance · Quản lý chấm công` | `GET /api/attendance/manage` + làm giàu `AdjustmentResponse` (`employeeCode`, `employeeName`, `workDate`) | Xem toàn bộ bảng chấm công, lọc phòng ban / từ khóa / đi muộn / về sớm / thiếu check-out, xem modal chi tiết và duyệt điều chỉnh công. Admin/HR xem toàn công ty; Manager tự động lọc theo phòng ban mình. |
| 2 | `accounts` & `permissions` | `GET /api/rbac/roles`, `GET /api/rbac/accounts`, `PUT /api/rbac/employees/{id}/roles` | Lọc theo vai trò thật, đổi vai trò trực tiếp (có chặn tự gỡ quyền `ADMIN`), xem ma trận & danh sách quyền RBAC thật từ DB. |
| 3 | `dashboard` | Mở rộng `HrDashboardResponse` & `ManagerDashboardResponse` thêm `dailySeries`, `lateArrivalsTop` (HR) và scoping phòng ban cho `MANAGER` | Biểu đồ 7 ngày gần nhất và bảng "Chấm công cần xem xét" hiển thị dữ liệu thật cho cả HR/Admin lẫn Manager. |
| 4 | `myleave` & `approval` | `GET /api/leave-requests/manage` + làm giàu `LeaveRequestResponse` (`employeeCode`, `employeeName`, `departmentName`, `approverName`, `decisionComment`, `decidedAt`) | Tab lọc `PENDING / APPROVED / REJECTED / ALL`, xem người duyệt và lý do từ chối ở cả người gửi lẫn người duyệt. |
| 5 | `profile` & `departments` | Mở rộng `GET /api/auth/me` (`departmentName`, `positionName`, `dateOfBirth`, `gender`, `hireDate`) và `DepartmentResponse.activeEmployeeCount` | Nhân viên thường (`EMPLOYEE`) xem đủ thông tin hồ sơ cá nhân; danh sách phòng ban hiển thị sĩ số `ACTIVE` trực tiếp từ backend. |

## Còn lại thuộc Nhóm 2 / ngoài phạm vi (chỉ thay đổi nếu thêm migration Flyway mới)

| # | Màn hình Figma | Nhu cầu thiết kế | Thực tế schema & DB | Ghi chú |
|---|---|---|---|---|
| 1 | `departments` (cột Manager phụ trách) | Gán và hiển thị Manager phụ trách từng phòng ban | Bảng `departments` chưa có cột `manager_id` | Cột hiển thị `—` ở chế độ API thật. |
| 2 | Ma trận phân quyền role `HR` | Figma kỳ vọng `HR` tạo/sửa phòng ban, chức vụ và duyệt đơn | Seed RBAC (`V4`) chưa cấp `DEPARTMENT_WRITE`, `POSITION_WRITE`, `LEAVE_APPROVE`, `ATTENDANCE_ADJUST_APPROVE` cho role `HR` | FE ẩn/hiện theo `permissions[]` từ `GET /auth/me`. |
| 3 | `clock` (chấm công trên web) | MVP Web không bắt buộc GPS | `PunchRequest` yêu cầu GPS trong geofence `LOC_HQ` (`200m`) và có ca ngày hôm đó | Giữ nguyên quy tắc bảo mật geofence của backend; có `VITE_USE_MOCK=true` để demo UI thuần. |
| 4 | `employeeadd` | Form thêm nhân viên không bắt buộc nhập mật khẩu | `EmployeeCreationRequest` yêu cầu `password` tối thiểu 8 ký tự | Form thêm nhân viên giữ trường `Mật khẩu khởi tạo *`. |
| 5 | `employees` lọc kết hợp đa điều kiện | Kết hợp đồng thời `keyword + departmentId + status` ở backend | `EmployeeService.search()` chỉ áp dụng 1 điều kiện | FE tải trang lớn và lọc kết hợp phía client khi chọn nhiều bộ lọc. |
| 6 | CORS dev environment | Gọi API từ `http://localhost:5173` tới `8081` | Backend chưa mở CORS | Proxy `/api` trong `hrms-web/vite.config.js` chuyển tiếp tới `VITE_API_BASE_URL`. |
