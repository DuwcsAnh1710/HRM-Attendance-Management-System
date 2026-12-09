# Bộ dữ liệu mẫu phát triển (`hrms-web/dev-seed`)

Thư mục này chứa kịch bản tạo dữ liệu demo cho `hrms-api` thật với `VITE_USE_MOCK=false`. Dùng để trình diễn dashboard, phân quyền, chấm công và nghỉ phép. Flyway tạo schema trước khi chạy seed. CI vẫn dùng dữ liệu kiểm thử riêng.

## Nguyên tắc an toàn

- **Chỉ chạy local**: `seed.mjs` từ chối mọi `API_BASE` không phải `localhost` hoặc `127.0.0.1`, và bắt buộc phải đặt biến môi trường `SEED_CONFIRM=yes`.
- **Cô lập dữ liệu demo**: toàn bộ dữ liệu demo dùng mã bắt đầu bằng `DEMO_` và email kết thúc bằng `@demo.hrms.local`. Không chạm vào tài khoản hệ thống có sẵn (`admin@hrms.local`, `nhanvien@gmail.com`).
- **Tạo mật khẩu đúng chuẩn**: mọi tài khoản được tạo qua `POST /employees` để `hrms-api` tự băm mật khẩu.
- **Chạy lại an toàn (Idempotent)**: cả `seed.mjs` và `history.sql` đều kiểm tra tồn tại trước khi ghi hoặc dùng `ON CONFLICT DO NOTHING`.

## Biến môi trường

| Biến | Mặc định | Mô tả |
|---|---|---|
| `SEED_CONFIRM` | *(bắt buộc)* | Phải đặt `yes` mới cho phép ghi hoặc `--reset`. |
| `API_BASE` | `http://localhost:8081/api` | URL gốc của `hrms-api` (chỉ chấp nhận `localhost` / `127.0.0.1`). |
| `ADMIN_EMAIL` | `admin@hrms.local` | Email tài khoản Admin có sẵn trên DB đang chạy. |
| `ADMIN_PASSWORD` | `Admin@12345` | Mật khẩu tương ứng của tài khoản Admin trên DB demo. |
| `DEMO_PASSWORD` | `Demo@12345` | Mật khẩu chung cho toàn bộ tài khoản `@demo.hrms.local`. |
| `PG_CONTAINER`, `PG_USER`, `PG_DB` | `hrms-postgres`, `hrms_user`, `hrms_db` | Đích PostgreSQL local cho tác vụ SQL của script. Đồng bộ các tham số của lệnh `docker exec` bên dưới nếu thay đổi đích. |

## Thứ tự lệnh khởi tạo

Chạy các lệnh từ thư mục gốc. Khởi động stack development và đợi API health báo `UP`. Nếu dùng DB demo trắng, cấu hình `FLYWAY_ADMIN_EMAIL` và `FLYWAY_ADMIN_PASSWORD_HASH` trước lần khởi động đầu. Đặt `ADMIN_EMAIL` và `ADMIN_PASSWORD` theo tài khoản vừa tạo.

Kịch bản GPS cần `LOC_HQ` và `POL_DEFAULT` có geofence. Với DB trắng, có thể bật `FLYWAY_SEED_LOCATION=true` trong môi trường API trước khi Flyway chạy V6. Khi dùng Compose, thêm biến này vào môi trường của service `hrms-api` qua file override local. Với DB đã chạy V6, cấu hình địa điểm và policy qua màn hình quản trị.

Ví dụ tạo `docker-compose.override.yml` ở thư mục gốc của môi trường demo trắng. Compose sẽ tự đọc file này khi chạy `docker compose --profile full up -d --build`.

```yaml
services:
  hrms-api:
    environment:
      FLYWAY_SEED_LOCATION: "true"
```

Sau khi nạp `history.sql`, khởi động lại API dev và đợi health báo `UP`. SQL gán role trực tiếp nên cache quyền có thể vẫn giữ quyền cũ từ bước setup và làm thao tác duyệt nghỉ trả HTTP 403.

### Windows PowerShell 5.1

```powershell
# Bước 1: Tạo phòng ban (kèm gán Manager phụ trách), chức vụ, 14 nhân viên, địa điểm/chính sách, ca làm việc, gán ca & hạn mức phép qua REST API
$env:SEED_CONFIRM = "yes"
node hrms-web\dev-seed\seed.mjs --step=setup

# Bước 2: Gán role ADMIN/HR/MANAGER + nạp lịch sử chấm công 30 ngày & trạng thái hôm nay bằng SQL
Get-Content -Raw -Encoding UTF8 "hrms-web\dev-seed\history.sql" | docker exec -i hrms-postgres psql -U hrms_user -d hrms_db -v ON_ERROR_STOP=1
docker compose --profile full restart hrms-api

# Bước 3: Tạo & xử lý đơn nghỉ phép, điều chỉnh công, check-in live + lần chấm công thất bại qua REST API
# Chờ API health báo UP trước khi chạy.
$env:SEED_CONFIRM = "yes"
node hrms-web\dev-seed\seed.mjs --step=workflows
```

### Bash / Linux / macOS

```bash
SEED_CONFIRM=yes node hrms-web/dev-seed/seed.mjs --step=setup
docker exec -i hrms-postgres psql -U hrms_user -d hrms_db -v ON_ERROR_STOP=1 < hrms-web/dev-seed/history.sql
docker compose --profile full restart hrms-api
# Chờ API health báo UP trước khi chạy.
SEED_CONFIRM=yes node hrms-web/dev-seed/seed.mjs --step=workflows
```

Sau khi đã chạy đủ 3 bước, những lần chạy lại `SEED_CONFIRM=yes node hrms-web/dev-seed/seed.mjs` sẽ tự nhận diện `DEMO_MGR_IT` đã có role `MANAGER` và chạy idempotent cả `setup` lẫn `workflows` mà không tạo trùng.

Ngày 08/12/2026, cả ba bước chạy thành công trên PostgreSQL trắng theo cấu hình trên. Kết quả gồm 14 nhân viên demo chuẩn cơ cấu doanh nghiệp (4 phòng ban có Manager phụ trách, 5 chức vụ, địa điểm chi nhánh, chính sách chấm công, hồ sơ CCCD xác thực, thiết bị, sinh trắc học), các trạng thái đơn nghỉ và điều chỉnh công, một check-in thành công, một lần bị chặn ngoài geofence và một lần bị chặn do sai số GPS.

## Cách reset dữ liệu DEMO

Lệnh `--reset` chỉ đếm và xóa các bản ghi có đánh dấu `DEMO_*` / `@demo.hrms.local`, có bước in trước số dòng sẽ xóa và yêu cầu nhập `YES` để xác nhận:

```powershell
$env:SEED_CONFIRM = "yes"
node hrms-web\dev-seed\seed.mjs --reset
```

## Bảng tài khoản demo (Mật khẩu chung: `Demo@12345`)

| Mã NV | Họ tên | Email | Vai trò | Phòng ban / Chức vụ | Màn hình & kịch bản nên thử |
|---|---|---|---|---|---|
| `EMP_ADMIN` *(gốc)* | System Administrator | Email theo cấu hình Flyway | `ADMIN` | — | Tài khoản quản trị tạo trước khi chạy seed |
| `DEMO_ADMIN` | Lê Đức Anh | `admin@demo.hrms.local` | `ADMIN` + `EMPLOYEE` | Ban Giám đốc / Giám đốc điều hành | Toàn quyền quản trị, phụ trách `DEMO_BOD` (`/dashboard`, `/departments`, `/positions`, `/accounts`, `/permissions`, `/approval`, `/attendance`) |
| `DEMO_HR01` | Trần Vĩ Ân | `hr@demo.hrms.local` | `HR` + `EMPLOYEE` | Nhân sự / Trưởng nhóm | Dashboard HR, phụ trách phòng `DEMO_HR`, quản lý `/employees`, `/leave-balances`, `/biometrics`, `/devices`, xuất CSV |
| `DEMO_HR02` | Ngô Bảo Châu | `hr.staff@demo.hrms.local` | `HR` + `EMPLOYEE` | Nhân sự / Chuyên viên nhân sự | Nhân sự dưới quyền tại `DEMO_HR`, test phân công & thao tác nghiệp vụ HR |
| `DEMO_MGR_IT` | Nguyễn Thị Phương Anh | `manager.it@demo.hrms.local` | `MANAGER` + `EMPLOYEE` | Công nghệ thông tin / Trưởng nhóm | Phụ trách `DEMO_IT`, `/dashboard`, `/approval` (duyệt đơn nghỉ, kiểm tra **chặn tự duyệt** đơn của chính mình), `/attendance` |
| `DEMO_MGR_SALES` | Đổ Hoài Anh | `manager.sales@demo.hrms.local` | `MANAGER` + `EMPLOYEE` | Kinh doanh / Trưởng nhóm | Phụ trách `DEMO_SALES`, `/dashboard`, `/approval`, `/attendance` (duyệt/từ chối đơn khối Kinh doanh) |
| `DEMO_IT01` | Trần Văn Định | `dinh.it@demo.hrms.local` | `EMPLOYEE` | Công nghệ thông tin / Lập trình viên | `/personal`, `/clock` (đã check-in hôm nay), `/myleave` (đơn APPROVED + PENDING nửa buổi), lịch sử đi muộn & thiếu check-out |
| `DEMO_IT02` | Phan Văn Thạnh | `thanh.it@demo.hrms.local` | `EMPLOYEE` | Công nghệ thông tin / Lập trình viên | `/clock` (check-in muộn hôm nay), `/myleave` (đơn nửa buổi sáng đã duyệt), có đơn điều chỉnh PENDING |
| `DEMO_IT03` | Cù Bảo Tiệp | `tiep.it@demo.hrms.local` | `EMPLOYEE` | Công nghệ thông tin / Lập trình viên | `/clock` (check-in qua API hôm nay -> thử **check-out sớm**), `/myleave` (đơn REJECTED), lịch sử ABSENT & điều chỉnh APPROVED |
| `DEMO_IT04` | Trần Minh Nhật | `nhat.it@demo.hrms.local` | `EMPLOYEE` | Công nghệ thông tin / Lập trình viên | `/clock` (chưa check-in hôm nay, có lần thử thất bại `OUTSIDE_GEOFENCE`), có đơn nghỉ PENDING |
| `DEMO_SALES01` | Nguyễn Quốc Bảo | `bao.sales@demo.hrms.local` | `EMPLOYEE` | Kinh doanh / Nhân viên kinh doanh | `/myleave` (đơn SICK APPROVED & đơn CANCELLED), lịch sử điều chỉnh REJECTED |
| `DEMO_SALES02` | Võ Ngọc Lan | `lan.sales@demo.hrms.local` | `EMPLOYEE` | Kinh doanh / Nhân viên kinh doanh | Ca sáng (`06:00–14:00`), `/clock`, lịch sử thất bại `GPS_ACCURACY_EXCEEDED`, đơn PENDING |
| `DEMO_SALES03` | Lý Thanh Tùng | `tung.sales@demo.hrms.local` | `EMPLOYEE` | Kinh doanh / Nhân viên kinh doanh | Ca sáng (`06:00–14:00`), `/clock` (thất bại `GPS_ACCURACY_EXCEEDED` hôm nay), đơn UNPAID PENDING |
| `DEMO_INACTIVE` | Phạm Minh Khôi | `inactive@demo.hrms.local` | `EMPLOYEE` *(INACTIVE)* | Kinh doanh / Nhân viên kinh doanh | Màn hình `/login` để test lỗi tài khoản bị vô hiệu hóa (`code: 1007`) |
| `DEMO_NEW` | Hoàng Gia Hân | `newhire@demo.hrms.local` | `EMPLOYEE` | Công nghệ thông tin / Lập trình viên | Vào làm hôm nay, chưa gán ca/chấm công/đơn nghỉ để test **Empty State** trên `/personal`, `/clock`, `/myleave` |
