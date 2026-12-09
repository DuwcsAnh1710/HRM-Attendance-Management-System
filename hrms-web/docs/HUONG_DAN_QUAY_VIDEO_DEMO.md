# Kịch Bản & Quy Trình Quay Video Demo Hệ Thống HRMS

Tài liệu này hướng dẫn từng bước để **kiểm thử và quay video demo đầy đủ tất cả tính năng** của dự án **HRM & Attendance Management System** theo mô hình doanh nghiệp chuẩn (Ban Giám đốc, Nhân sự, CNTT, Kinh doanh).

---

## 1. Cơ cấu doanh nghiệp demo & Tài khoản sử dụng (Mật khẩu chung: `Demo@12345`)

### Cơ cấu tổ chức (4 Phòng ban — đều có Manager phụ trách)
- **Ban Giám đốc (`DEMO_BOD`)** — Phụ trách: `Lê Đức Anh` (`DEMO_ADMIN`)
- **Nhân sự (`DEMO_HR`)** — Phụ trách: `Trần Vĩ Ân` (`DEMO_HR01`)
- **Công nghệ thông tin (`DEMO_IT`)** — Phụ trách: `Nguyễn Thị Phương Anh` (`DEMO_MGR_IT`)
- **Kinh doanh (`DEMO_SALES`)** — Phụ trách: `Đổ Hoài Anh` (`DEMO_MGR_SALES`)

### Bảng tài khoản demo theo vai trò

| Vai trò quay video | Họ tên | Email | Mật khẩu | Vai trò / Đặc điểm dữ liệu |
|---|---|---|---|---|
| **Admin / CEO** | Lê Đức Anh | `admin@demo.hrms.local` | `Demo@12345` | `ADMIN` + `EMPLOYEE`, Ban Giám đốc, CCCD đã xác thực |
| **HR Trưởng** | Trần Vĩ Ân | `hr@demo.hrms.local` | `Demo@12345` | `HR` + `EMPLOYEE`, phụ trách phòng Nhân sự, CCCD đã xác thực |
| **HR Chuyên viên** | Ngô Bảo Châu | `hr.staff@demo.hrms.local` | `Demo@12345` | `HR` + `EMPLOYEE`, phòng Nhân sự, test HR quản lý hồ sơ |
| **Manager CNTT** | Nguyễn Thị Phương Anh | `manager.it@demo.hrms.local` | `Demo@12345` | `MANAGER` + `EMPLOYEE`, duyệt đơn CNTT, có đơn `PENDING` để test chặn tự duyệt |
| **Manager Kinh doanh** | Đổ Hoài Anh | `manager.sales@demo.hrms.local` | `Demo@12345` | `MANAGER` + `EMPLOYEE`, duyệt đơn khối Kinh doanh |
| **NV CNTT 1** | Trần Văn Định | `dinh.it@demo.hrms.local` | `Demo@12345` | Đã check-in hôm nay, có đơn điều chỉnh `PENDING`, CCCD + Sinh trắc học `ACTIVE` |
| **NV CNTT 2** | Phan Văn Thạnh | `thanh.it@demo.hrms.local` | `Demo@12345` | Check-in muộn hôm nay, có đơn điều chỉnh `PENDING`, Sinh trắc học `ACTIVE` |
| **NV CNTT 3** | Cù Bảo Tiệp | `tiep.it@demo.hrms.local` | `Demo@12345` | Đã check-in live hôm nay (`OPEN`) → dùng để quay cảnh **Check-out trên Web** |
| **NV CNTT 4** | Trần Minh Nhật | `nhat.it@demo.hrms.local` | `Demo@12345` | Chưa check-in hôm nay, có lịch sử lỗi `OUTSIDE_GEOFENCE`, CCCD chưa xác thực |
| **NV Kinh doanh 1** | Nguyễn Quốc Bảo | `bao.sales@demo.hrms.local` | `Demo@12345` | Có đơn nghỉ `CANCELLED`, thiết bị `REVOKED`, điều chỉnh `REJECTED` |
| **NV Kinh doanh 2** | Võ Ngọc Lan | `lan.sales@demo.hrms.local` | `Demo@12345` | Ca sáng (`06:00–14:00`), Sinh trắc học trạng thái `REVOKED`, đơn `PENDING` |
| **NV Kinh doanh 3** | Lý Thanh Tùng | `tung.sales@demo.hrms.local` | `Demo@12345` | Ca sáng (`06:00–14:00`), lỗi `GPS_ACCURACY_EXCEEDED`, đơn `PENDING` |
| **NV Mới** | Hoàng Gia Hân | `newhire@demo.hrms.local` | `Demo@12345` | Vào làm hôm nay, chưa gán ca/công/đơn → quay cảnh **Empty State** |
| **TK Bị khóa** | Phạm Minh Khôi | `inactive@demo.hrms.local` | `Demo@12345` | Trạng thái `INACTIVE` → quay cảnh **chặn đăng nhập (lỗi `1007`)** |

---

## 2. Chuẩn bị trước khi bấm Quay Video

1. Đảm bảo hệ thống đang chạy (`http://localhost:5173` và `http://localhost:8081/api/actuator/health` trả `UP`).
2. **Mẹo giả lập vị trí GPS trên trình duyệt (để quay cảnh Chấm công thật trên Web)**:
   - Mở trình duyệt Chrome/Edge → nhấn `F12` (DevTools) → bấm `Ctrl + Shift + P` → gõ **`Sensors`** → Enter.
   - Ở mục **Location**, chọn **Manage** hoặc **Other…**, nhập đúng tọa độ trụ sở `LOC_HQ`:
     - **Latitude**: `10.775844`
     - **Longitude**: `106.701823`
   - Đóng/thu gọn DevTools sang 1 bên (vẫn giữ tab Sensors hoạt động trong phiên trình duyệt đó).

---

## 3. Kịch bản quay từng phân cảnh (8–12 phút đầy đủ chức năng)

### Phân cảnh 1: Màn hình Đăng nhập, Bảo mật tài khoản & Trạng thái rỗng (1–1.5 phút)
1. Mở `http://localhost:5173/login`.
2. **Test tài khoản bị khóa**: Nhập `inactive@demo.hrms.local` / `Demo@12345` → bấm Đăng nhập → quay rõ thông báo lỗi tiếng Việt của mã `1007` (*Tài khoản bị vô hiệu hóa*).
3. **Test Quên mật khẩu**: Bấm link **Quên mật khẩu** (`/forgot-password`) → nhập `dinh.it@demo.hrms.local` → gửi yêu cầu và quay thông báo phản hồi từ Backend → quay lại `/login`.
4. **Test Empty State nhân viên mới**: Đăng nhập `newhire@demo.hrms.local` / `Demo@12345`:
   - Mở `/personal`, `/clock`, `/myleave` để cho thấy giao diện trạng thái trống gọn gàng, không lỗi.
   - Gõ thử trực tiếp URL `/employees` hoặc `/permissions` → cho thấy màn hình bảo vệ **`/403` (Không có quyền truy cập)**. Đăng xuất.

---

### Phân cảnh 2: Góc nhìn `ADMIN` — Thiết lập doanh nghiệp & Phân quyền (2–2.5 phút)
Đăng nhập: **`admin@demo.hrms.local`** / **`Demo@12345`**.

1. **Tổng quan toàn công ty (`/dashboard`)**:
   - Chỉ vào các KPI nhân sự, đi làm, vắng/cần xem xét, biểu đồ 7 ngày gần nhất, và bảng chấm công cần xem xét.
2. **Tổ chức & Phòng ban (`/departments`, `/positions`)**:
   - Vào `/departments`: quay rõ 4 phòng ban và cột **Manager phụ trách** đều hiển thị tên thật.
   - Bấm **Sửa** 1 phòng ban để show ô chọn **Manager phụ trách**.
   - Lướt qua `/positions` show 5 chức vụ.
3. **Tài khoản & Phân quyền động (`/accounts`, `/permissions`)**:
   - Vào `/accounts`: thử lọc theo vai trò (`ADMIN`, `HR`, `MANAGER`, `EMPLOYEE`).
   - Vào `/permissions`:
     - Show ma trận quyền chi tiết giữa 4 vai trò.
     - Bấm **Chỉnh sửa quyền** cho vai trò `ADMIN` → chỉ rõ ô `RBAC_MANAGE` bị vô hiệu hóa để chống tự khóa quyền quản trị.
     - Bấm **Chỉnh sửa quyền** cho `HR` hoặc `MANAGER`, giải thích cấu hình RBAC động lưu DB thật.
4. **Địa điểm, Chính sách & Ca làm việc (`/work-locations`, `/attendance-policies`, `/shifts`)**:
   - `/work-locations`: show 3 địa điểm (`LOC_HQ`, `Chi nhánh Quận 7`, `Đà Nẵng INACTIVE`), thử bấm **Tạo địa điểm** để show validate Lat/Lng.
   - `/attendance-policies`: show `POL_DEFAULT` (GPS) và `DEMO_POL_STRICT` (Face + GPS 50m).
   - `/shifts` & `/shift-assignments`: show `Ca hành chính (08:00–17:00)` và `Ca sáng (06:00–14:00)`, chuyển tab **Gán ca làm việc** → chọn `Trần Văn Định` để show lịch phân ca T2–T6.
5. Đăng xuất `ADMIN`.

---

### Phân cảnh 3: Góc nhìn `HR` — Hồ sơ nhân sự, CCCD, Sinh trắc học, Thiết bị & CSV (2–2.5 phút)
Đăng nhập: **`hr@demo.hrms.local`** / **`Demo@12345`** (Trần Vĩ Ân).

1. **Kiểm tra phân quyền Sidebar**:
   - Chỉ rõ nhóm **QUẢN TRỊ** của `HR` **không có** `Tài khoản` và `Phân quyền`, chỉ có các mục nghiệp vụ được cấp quyền (`Địa điểm`, `Chính sách`, `Thiết bị`, `Sinh trắc học`).
2. **Danh sách nhân viên & Lọc kết hợp (`/employees`)**:
   - Kết hợp đồng thời **Từ khóa + Phòng ban (CNTT) + Trạng thái (ACTIVE)** để show lọc trực tiếp từ server.
3. **Hồ sơ nhân viên & Xác thực CCCD (`/employees/:id`, `/employees/new`)**:
   - Mở chi tiết **Trần Văn Định (`DEMO_IT01`)** → kéo xuống khối **Thông tin xác thực CCCD** (hiện `Đã xác thực` qua `NFC`, quốc tịch, quê quán, thường trú, ngày cấp/hết hạn).
   - Bấm **Chỉnh sửa**: chỉ rõ ô **Số CCCD** đã tự điền `079098000005`; thử xóa 1 chữ số để show **validate 12 số CCCD** bằng tiếng Việt, rồi bấm Hủy/Lưu.
4. **Cấp hạn mức phép năm (`/leave-balances`)**:
   - Chọn nhân viên `Hoàng Gia Hân (DEMO_NEW)`, loại phép `ANNUAL`, năm hiện tại, cấp `12` ngày → bấm **Lưu** → quay thông báo cấp phép thành công.
5. **Quản lý Sinh trắc học (`/biometrics`)**:
   - Quay danh sách nhân viên với các trạng thái `ACTIVE`, `REVOKED`, `NONE`.
   - Mở chi tiết hoặc bấm **Thu hồi** trên một hồ sơ (vd. `DEMO_SALES01` hoặc chỉ show hộp thoại xác nhận nguy hiểm rồi Hủy nếu muốn giữ nguyên mẫu).
6. **Quản lý Thiết bị chấm công (`/devices`)**:
   - Quay danh sách 7 thiết bị (`ACTIVE`, `LOCKED`, `REVOKED`).
   - Thử bấm **Mở khóa** thiết bị đang `LOCKED` (`Pixel 7` của `DEMO_IT04`) rồi **Khóa** lại để quay thao tác thật.
7. **Quản lý Chấm công & Xuất báo cáo CSV (`/attendance`, `/approval`)**:
   - Vào `/attendance`: bấm **Tải CSV** để tải file bảng công tháng.
   - Vào `/approval`: bấm **Tải CSV** để tải file báo cáo nghỉ phép.
8. Đăng xuất `HR`.

---

### Phân cảnh 4: Góc nhìn `EMPLOYEE` — Chấm công GPS live, Nghỉ phép & Điều chỉnh công (2 phút)
*(Đảm bảo Chrome DevTools Sensors đang đặt GPS tại `10.775844, 106.701823`.)*

1. Đăng nhập **`nhat.it@demo.hrms.local`** / **`Demo@12345`** (Trần Minh Nhật — chưa check-in hôm nay):
   - Vào `/profile`: show hồ sơ cá nhân & trạng thái CCCD chưa xác thực.
   - Vào `/clock`:
     - Quay bảng lịch sử các lần thử chấm công bên dưới có ghi nhận lần thất bại `OUTSIDE_GEOFENCE`.
     - Bấm nút **Check-in** thật → hệ thống xác minh GPS qua `hrms-api` và chuyển trạng thái sang **Đang làm việc (`OPEN`)** ngay lập tức.
   - Tạo **Yêu cầu điều chỉnh công** (hoặc dùng `dinh.it` cho thấy đơn điều chỉnh `PENDING` sẵn có).
   - Vào `/myleave`: bấm **Tạo đơn nghỉ phép** cho một ngày làm việc tuần sau → gửi thành công (đơn sẽ bắn thông báo sang Manager CNTT!). Đăng xuất.
2. *(Tùy chọn)* Đăng nhập nhanh **`tiep.it@demo.hrms.local`** → vào `/clock` → bấm **Check-out** để quay luồng kết thúc ca làm việc và tính tổng phút làm việc thực tế (`COMPLETED`).

---

### Phân cảnh 5: Góc nhìn `MANAGER` — Chuông thông báo, Phê duyệt & Chặn tự duyệt (2 phút)
Đăng nhập: **`manager.it@demo.hrms.local`** / **`Demo@12345`** (Nguyễn Thị Phương Anh).

1. **Chuông Thông báo trên Header (`NotificationBell`)**:
   - Chỉ rõ chấm đỏ số thông báo chưa đọc ở góc phải Header (vừa nhận từ đơn nghỉ mới của `Trần Minh Nhật`).
   - Mở danh sách thông báo → bấm vào thông báo mới → hệ thống tự điều hướng sang **`/approval`**.
2. **Xử lý nghỉ phép & Chặn tự duyệt (`/approval`)**:
   - **Duyệt** đơn nghỉ vừa gửi của `Trần Minh Nhật` kèm ghi chú (hoặc **Từ chối** kèm lý do).
   - Tìm đơn `PENDING` của chính `Nguyễn Thị Phương Anh (DEMO_MGR_IT)` → bấm **Duyệt** → quay rõ thông báo lỗi **chặn tự duyệt đơn của chính mình** từ Backend.
3. **Duyệt điều chỉnh công (`/attendance`)**:
   - Mở danh sách điều chỉnh công đang chờ (`DEMO_IT01`, `DEMO_IT02`) → bấm **Duyệt** đơn của `Trần Văn Định` → xác nhận cập nhật giờ check-out và tổng công.
4. **Dashboard phạm vi phòng ban (`/dashboard`)**:
   - Chỉ rõ số liệu trên Dashboard của Manager chỉ tổng hợp riêng phòng **Công nghệ thông tin** (có thể đăng nhập nhanh `manager.sales@demo.hrms.local` để so sánh số liệu phòng Kinh doanh).
5. Đăng xuất.

---

### Phân cảnh 6: Xác nhận thông báo phía Nhân viên & Nhật ký kiểm toán Backend (1 phút)
1. Đăng nhập lại **`nhat.it@demo.hrms.local`**:
   - Mở **Chuông thông báo** trên Header → thấy thông báo *"Đơn nghỉ phép đã được phê duyệt"* → bấm **Đánh dấu tất cả đã đọc**.
   - Vào `/myleave` thấy trạng thái đơn đã đổi sang `APPROVED` và số ngày phép còn lại đã tự trừ.
2. **Chứng minh Audit Log & Health của hệ thống**:
   - Mở tab **`http://localhost:8081/api/actuator/health`** → hiện `{"status":"UP"}`.
   - Mở Swagger **`http://localhost:8081/api/swagger-ui.html`**, Authorize bằng token của `admin@demo.hrms.local`, gọi **`GET /api/admin/audit-logs`** để show toàn bộ nhật ký kiểm toán các thao tác quản trị vừa quay trong video (cấp phép, khóa/mở khóa thiết bị, duyệt/cập nhật...).

---

## 4. Khôi phục dữ liệu sạch sau khi quay thử (nếu muốn quay lại từ đầu)
Nếu bạn đã bấm duyệt/check-in trong lúc quay nháp và muốn đưa dữ liệu demo về trạng thái ban đầu trước khi quay chính thức:
```powershell
Set-Location d:\VSCode\HKDN\HRM-Attendance-Management-System
$env:SEED_CONFIRM = "yes"
node hrms-web\dev-seed\seed.mjs --reset
# Gõ YES để xác nhận xóa dữ liệu DEMO_*

# Sau đó nạp lại bộ dữ liệu chuẩn 1 doanh nghiệp:
$env:SEED_CONFIRM = "yes"
node hrms-web\dev-seed\seed.mjs --step=setup
Get-Content -Raw -Encoding UTF8 "hrms-web\dev-seed\history.sql" | docker exec -i hrms-postgres psql -U hrms_user -d hrms_db -v ON_ERROR_STOP=1
docker compose --profile full restart hrms-api
# Đợi API health UP (~15s), rồi chạy:
$env:SEED_CONFIRM = "yes"
node hrms-web\dev-seed\seed.mjs --step=workflows
```
