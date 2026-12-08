# API Gaps — Đối chiếu `hrms-web` ↔ `hrms-api`

Tài liệu này cập nhật đối chiếu giữa frontend `hrms-web/` và mã nguồn thực tế trong `hrms-api/` (đồng bộ tới các migration `V9`–`V14`).

## Đã giải quyết hoàn toàn (dữ liệu thật `VITE_USE_MOCK=false` hoạt động đầy đủ)

| # | Màn hình / Chức năng | Endpoint & cập nhật từ `hrms-api` | Ghi chú triển khai trên `hrms-web` |
|---|---|---|---|
| 1 | `departments` (Manager phụ trách) | `V9` thêm `departments.manager_id`; `DepartmentResponse.managerName` & `DepartmentRequest.managerId` | `DepartmentsPage` hiển thị `r.managerName \|\| '—'` và cho chọn `managerId` trong modal Tạo/Sửa. |
| 2 | Ma trận & chỉnh sửa quyền RBAC | `V10`/`V11` cấp `DEPARTMENT_WRITE`, `POSITION_WRITE`, `LEAVE_APPROVE`, `ATTENDANCE_ADJUST_APPROVE`, `BIOMETRIC_WRITE` cho `HR`; thêm `PUT /api/rbac/roles/{roleId}/permissions` | `PermissionsPage` cập nhật ma trận quyền `HR` và bổ sung modal chỉnh sửa quyền từng vai trò (vô hiệu hóa bỏ `RBAC_MANAGE` với `ADMIN`). |
| 3 | Lọc kết hợp nhân viên & hồ sơ CCCD | `GET /api/employees` hỗ trợ lọc kết hợp `keyword + departmentId + status`; `V13` thêm thông tin xác thực CCCD vào `EmployeeResponse` | `EmployeesPage` bỏ workaround lọc phía client; `EmployeeFormPage` prefill & validate 12 số CCCD; `EmployeeDetailPage` & `ProfilePage` hiển thị khối xác thực CCCD. |
| 4 | Xuất báo cáo CSV | `GET /api/attendance/export`, `GET /api/leaves/export` (`REPORT_VIEW`) | `AttendanceManagePage` & `LeaveApprovalPage` thêm nút "Tải CSV" dùng `fetch` + `Authorization: Bearer ...` + `Blob` + `URL.revokeObjectURL`. |
| 5 | Ca làm việc & Gán ca | `GET/POST/PUT /api/shifts`, `PATCH /api/shifts/{id}/status`, `GET/POST/PUT /api/shift-assignments` | `ShiftsPage` quản lý ca làm việc & gán ca (`/shifts`, `/shift-assignments`). |
| 6 | Cấp số dư phép năm | `POST /api/leave-balances/allocate` (`LEAVE_BALANCE_MANAGE`) | `LeaveBalancesPage` cấp/điều chỉnh số dư phép theo nhân viên, loại phép và năm. |
| 7 | Địa điểm & Chính sách chấm công | `/api/work-locations` & `/api/attendance-policies` (`LOCATION_*`, `POLICY_*`) | `WorkLocationsPage` & `AttendancePoliciesPage` hỗ trợ CRUD, bật/tắt trạng thái, gán chính sách theo phòng ban hoặc nhân viên. |
| 8 | Thiết bị chấm công | `/api/devices` & `DELETE /api/devices/{id}` (`DEVICE_*`) | `DevicesPage` hỗ trợ lọc, khóa/mở khóa cho `ADMIN`/`HR` và thu hồi thiết bị (`DELETE /api/devices/{id}`). |
| 9 | Quản trị sinh trắc học | `GET /api/admin/biometric/employees`, `POST /api/admin/biometric/employees/{id}/revoke` | `BiometricsPage` (`ADMIN`/`HR` + `BIOMETRIC_READ`/`BIOMETRIC_WRITE`) cho phép xem trạng thái khuôn mặt/CCCD và thu hồi xác thực. |

## API còn thiếu ở Backend (frontend đang dùng fallback / giới hạn thao tác)

| # | Endpoint còn thiếu | Method & Contract mong muốn | Tác động & cách `hrms-web` đang xử lý |
|---|---|---|---|
| 1 | Danh mục toàn bộ quyền RBAC (`GET /api/rbac/permissions` hoặc `GET /api/permissions`) | `GET` → `ApiResponse<List<PermissionResponse>>` (`{ id, code, name, description }`) | Backend hiện chỉ trả các quyền đang được gán trong `GET /api/rbac/roles`. `PermissionsPage` đang ghép danh sách quyền từ các role hiện có + danh sách `KNOWN_PERMISSION_CODES` tĩnh trong code. |
| 2 | Xem số dư phép năm theo `employeeId` cho quản trị viên (`GET /api/leave-balances?employeeId={uuid}&year={yyyy}`) | `GET` (`LEAVE_BALANCE_MANAGE`) → `ApiResponse<List<LeaveBalanceResponse>>` | `GET /api/leave-balances` hiện chỉ lấy theo tài khoản đăng nhập (`me()`), còn `POST /api/leave-balances/allocate` không cho `days == allocatedDays`. `LeaveBalancesPage` chưa thể hiển thị số dư hiện tại của nhân viên khác trước khi nhập số mới; cần chọn trực tiếp nhân viên + loại phép + số ngày mục tiêu. |
| 3 | Danh sách gán ca toàn công ty (`GET /api/shift-assignments` không bắt buộc `employeeId`) | `GET /api/shift-assignments?employeeId=&shiftId=&status=&page=&size=` → `PageResponse<ShiftAssignmentResponse>` | Endpoint hiện tại bắt buộc chọn một `employeeId` cụ thể. Tab "Gán ca làm việc" trong `ShiftsPage` yêu cầu người dùng chọn nhân viên trước khi tải lịch gán ca. |

## Lưu ý cấu hình môi trường & nghiệp vụ giữ nguyên từ Backend

- **`clock` (chấm công trên web)**: `PunchRequest` vẫn yêu cầu tọa độ GPS hợp lệ theo policy/geofence và ca làm việc ngày hôm đó; bật `VITE_USE_MOCK=true` nếu cần demo UI không có GPS/ca trực.
- **`employeeadd`**: `EmployeeCreationRequest` yêu cầu `password` tối thiểu 8 ký tự khi tạo nhân viên mới.
- **CORS dev environment**: Proxy `/api` trong `hrms-web/vite.config.js` chuyển tiếp tới `VITE_API_BASE_URL` (mặc định `http://localhost:8081`).
