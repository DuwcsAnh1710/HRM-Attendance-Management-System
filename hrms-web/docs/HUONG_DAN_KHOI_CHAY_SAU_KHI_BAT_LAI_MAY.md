# Hướng Dẫn Khởi Chạy Dự Án Sau Khi Tắt Máy / Khởi Động Lại Máy

Tài liệu này dành riêng cho trường hợp bạn đã **tắt máy tính hoặc khởi động lại Windows** và muốn bật toàn bộ hệ thống (`Postgres`, `Face Service`, `Backend API`, `Web Frontend`) lên lại để dùng hoặc quay video demo, **giữ nguyên toàn bộ dữ liệu và tài khoản đã tạo trước đó**.

---

## Cách 1: Bật nhanh trọn bộ bằng Docker Compose (Khuyên dùng — chỉ 1 lệnh)

> **Lưu ý**: Do Docker image và database volume (`postgres_data`) đã được build và lưu sẵn từ trước, bạn **KHÔNG cần** chạy `--build` hay `down -v` (không làm mất dữ liệu demo).

### Bước 1: Mở Docker Desktop
- Mở ứng dụng **Docker Desktop** trên Windows.
- Chờ khoảng 20–40 giây đến khi góc dưới bên trái Docker Desktop báo màu xanh (**Engine running**).

### Bước 2: Chạy lại toàn bộ 4 service
Mở **PowerShell** và chạy:
```powershell
Set-Location d:\VSCode\HKDN\HRM-Attendance-Management-System
docker compose --profile full up -d
```

### Bước 3: Kiểm tra hệ thống đã sẵn sàng
Chờ khoảng 10–15 giây cho Spring Boot khởi động xong, rồi chạy kiểm tra:
```powershell
docker compose --profile full ps
Invoke-RestMethod http://127.0.0.1:8081/api/actuator/health
```
- **Đạt yêu cầu khi**:
  - 4 container (`hrms-postgres`, `hrms-face-service`, `hrms-api-1`, `hrms-web-1`) đều ở trạng thái `Up` / `healthy`.
  - Lệnh `Invoke-RestMethod` trả về `status : UP`.
- Mở trình duyệt truy cập ngay:
  - **Web App**: `http://localhost:5173`
  - **Swagger API**: `http://localhost:8081/api/swagger-ui.html`

---

## Cách 2: Chạy Database trong Docker, chạy Backend & Web trực tiếp bằng Maven/Node (khi cần sửa code)

Nếu bạn muốn tự bật `hrms-api` và `hrms-web` ở 2 cửa sổ terminal riêng:

```powershell
# 1. Đảm bảo Docker Desktop đang chạy, chỉ bật PostgreSQL (+ Face Service nếu cần)
Set-Location d:\VSCode\HKDN\HRM-Attendance-Management-System
docker compose up -d postgres face-service
```

Mở **Terminal 1** chạy Backend:
```powershell
Set-Location d:\VSCode\HKDN\HRM-Attendance-Management-System\hrms-api
$env:JAVA_TOOL_OPTIONS = '-Duser.timezone=Asia/Ho_Chi_Minh'
$env:SERVER_PORT = '8081'
.\mvnw.cmd spring-boot:run
```

Mở **Terminal 2** chạy Web (sau khi Terminal 1 hiện `Started HrmsApplication`):
```powershell
Set-Location d:\VSCode\HKDN\HRM-Attendance-Management-System\hrms-web
npm.cmd run dev
```

---

## Tắt hệ thống an toàn trước khi tắt máy (tùy chọn)
Nếu muốn dừng các container gọn gàng trước khi tắt máy mà vẫn **giữ nguyên dữ liệu**:
```powershell
Set-Location d:\VSCode\HKDN\HRM-Attendance-Management-System
docker compose --profile full stop
```
> **CẢNH BÁO**: Không chạy `docker compose down -v` nếu bạn muốn giữ dữ liệu hiện có, vì cờ `-v` sẽ xóa volume `postgres_data`.

---

## Xử lý nhanh các lỗi thường gặp khi bật lại máy

1. **Lỗi `failed to connect to the docker API ... dockerDesktopLinuxEngine`**
   - **Nguyên nhân**: Docker Desktop chưa được mở hoặc chưa khởi động xong.
   - **Cách sửa**: Mở Docker Desktop, chờ tới khi icon không còn nhấp nháy rồi chạy lại `docker compose --profile full up -d`.

2. **Web vào được `http://localhost:5173` nhưng đăng nhập báo "Không kết nối được máy chủ"**
   - **Nguyên nhân**: `hrms-api-1` vẫn đang khởi động (Spring Boot mất ~10–15 giây sau khi Postgres lên) hoặc container API bị dừng.
   - **Cách sửa**: Chạy `docker compose --profile full logs --tail 30 hrms-api` để kiểm tra, hoặc đợi thêm vài giây rồi kiểm tra lại `http://127.0.0.1:8081/api/actuator/health`.

3. **Lỗi chiếm cổng (`ports are not available` / `address already in use` ở `5433`, `8081`, `5173`)**
   - **Nguyên nhân**: Một tiến trình khác hoặc terminal cũ đang giữ cổng.
   - **Cách sửa**: Chạy `netstat -ano | Select-String ":5433|:8081|:5173"` để xem PID đang chiếm cổng và tắt tiến trình cũ (ví dụ `npm run dev` hoặc `java` chạy ngoài Docker) nếu đang dùng Cách 1.

4. **Ngày quay video khác ngày nạp seed nên thiếu trạng thái chấm công "Hôm nay"**
   - **Nguyên nhân**: Dữ liệu `history.sql` và `--step=workflows` dùng ngày tương đối (`CURRENT_DATE`). Nếu sang ngày mới mà muốn có lại trạng thái hôm nay (`tiep.it` đang check-in `OPEN`, `dinh.it` có công hôm nay, đơn tương lai mới), chỉ cần chạy lại `history.sql` → restart API → `--step=workflows` (không mất dữ liệu khác):
     ```powershell
     Set-Location d:\VSCode\HKDN\HRM-Attendance-Management-System
     Get-Content -Raw -Encoding UTF8 "hrms-web\dev-seed\history.sql" | docker exec -i hrms-postgres psql -U hrms_user -d hrms_db -v ON_ERROR_STOP=1
     docker compose --profile full restart hrms-api
     # Chờ /api/actuator/health báo UP, sau đó chạy:
     $env:SEED_CONFIRM = "yes"
     node hrms-web\dev-seed\seed.mjs --step=workflows
     ```
