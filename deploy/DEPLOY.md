# Triển khai HRMS

## Chuẩn bị

```bash
cp .env.prod.example .env.prod
chmod 600 .env.prod
docker compose --env-file .env.prod -f docker-compose.prod.yml \
  --profile db --profile web --profile face --profile tunnel config --quiet
```

Điền `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET` (ít nhất 64 byte),
`BIOMETRIC_ENC_KEY` (32 byte mã hóa Base64), `FACE_SERVICE_API_KEY`,
`APP_FRONTEND_BASE_URL` và `APP_CORS_ALLOWED_ORIGINS`. Dùng cùng giá trị khóa cho
`FACE_API_KEY` ở face-service và `FACE_SERVICE_API_KEY` ở API.
Với DB trắng, đặt cả `FLYWAY_ADMIN_EMAIL` và `FLYWAY_ADMIN_PASSWORD_HASH`
(BCrypt, dùng dấu nháy đơn trong dotenv). Flyway tự áp dụng migration khi API chạy.
DB cũ đã chạy V2/V3/V5 phiên bản trước khi sửa checksum cần thực hiện quy trình
`flyway:repair` đã kiểm chứng cho đúng DB và schema trước khi đổi image.

Khi bật profile `face`, chuẩn bị hai tệp ONNX trong `face-service/models/` theo
[README face-service](../face-service/README.md) trước khi build.
Image chứa model tại thời điểm build. Probe báo chưa khỏe nếu model chưa nạp được.
Giữ `MAIL_ENABLED=false` nếu chưa có SMTP. Khi bật, đặt `MAIL_FROM`, `SMTP_HOST`,
`SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`, `SMTP_AUTH` và `SMTP_STARTTLS`.

Mọi lệnh Compose dưới đây chạy ở thư mục gốc. Các service API, face-service và DB
chỉ có mạng nội bộ Compose. Nginx là service duy nhất có cổng host được publish.
Image web nhận `VITE_API_BASE_URL` lúc build và `HRMS_API_UPSTREAM` lúc chạy.

## 1. VPS All-in-One

Dùng `DB_URL=jdbc:postgresql://postgres:5432/hrms_db`. Nếu đổi DB hoặc user,
đồng bộ `POSTGRES_DB`, `POSTGRES_USER` và mật khẩu với cấu hình JDBC.

```bash
docker compose --env-file .env.prod -f docker-compose.prod.yml --profile db up -d --wait postgres
docker compose --env-file .env.prod -f docker-compose.prod.yml --profile db --profile web --profile face up -d --build
curl -fsS http://127.0.0.1/api/actuator/health
```

Cổng HTTP mặc định là 80. Dùng reverse proxy TLS trên host hoặc thêm listener
`listen 443 ssl`, mount certificate, rồi publish `443:443` trên service `web`.
Nếu TLS chạy ở proxy host, đặt `WEB_BIND_ADDRESS=127.0.0.1` và `WEB_HTTP_PORT=8082`
để proxy localhost chuyển tiếp. Để rate-limit theo IP người dùng, cấu hình
Nginx real-IP chỉ tin cậy địa chỉ của proxy TLS, vốn phải ghi đè header IP
do client gửi.

## 2. Coolify

Tạo tài nguyên Docker Compose từ repo, đặt base directory là `/` và Compose file
là `docker-compose.prod.yml`. Nhập biến từ `.env.prod.example` vào môi trường
của tài nguyên. Đặt `COMPOSE_PROFILES=db,web,face`, `WEB_BIND_ADDRESS=127.0.0.1` và
`WEB_HTTP_PORT=8082` để tránh xung đột với proxy Coolify. Gắn domain HTTPS cho
service `web` vào cổng **container** 80 và deploy. Với DB do Coolify quản lý
riêng, dùng `COMPOSE_PROFILES=web,face` và JDBC URL của tài nguyên DB đó.
Khi Coolify build từ Git, tải hai model lên máy chạy container, ví dụ vào
`/opt/hrms-models`. Thêm bind mount `/opt/hrms-models:/app/models:ro` cho
`face-service` trong cấu hình Compose trên Coolify để container đọc model.
Trên host có thể kiểm tra cấu hình tương đương bằng lệnh sau. [Coolify Docker Compose](https://coolify.io/docs/applications/builds/docker-compose)

```bash
COMPOSE_PROFILES=db,web,face docker compose --env-file .env.prod -f docker-compose.prod.yml config --quiet
```

Sau proxy Coolify (Traefik hoặc Caddy), khai báo Real-IP trong khối `server`
của Nginx. Thay địa chỉ minh họa bằng IP của proxy kết nối trực tiếp hoặc
CIDR của mạng dành riêng cho proxy. Xác minh proxy xử lý đúng chuỗi
`X-Forwarded-For` trước khi tin cậy nó.

```nginx
set_real_ip_from 192.0.2.10;
real_ip_header X-Forwarded-For;
real_ip_recursive on;
```

Giữ `proxy_set_header X-Forwarded-For $remote_addr;` để Nginx chuyển IP
đã xác minh sang API. Cấu hình này giúp `LoginRateLimiter` phân biệt người dùng
và tránh lỗi 429 do dùng chung IP của proxy. [Nginx Real IP](https://nginx.org/en/docs/http/ngx_http_realip_module.html)

## 3. PaaS tách dịch vụ

- **Render hoặc Railway cho API** dùng context `hrms-api`, Dockerfile
  `hrms-api/Dockerfile` trong repo và managed PostgreSQL. Dùng JDBC URL từ
  nhà cung cấp, bật TLS theo hướng dẫn của họ. Image tự ưu tiên `PORT` do nền
  tảng cấp. Đặt health path `/api/actuator/health`. Ingress công khai cần ghi
  đè `X-Forwarded-For` bằng IP đã xác minh để rate-limit đăng nhập dùng đúng IP.
  Nếu ingress không bảo đảm điều này, dùng Nginx ở trước API và giữ origin API
  riêng tư.
  [Render Docker](https://render.com/docs/docker) · [Render port và health check](https://render.com/docs/web-services#port-binding)
- **Hugging Face Docker Spaces cho face-service** triển khai thư mục
  `face-service` làm gốc repo Space, gồm Dockerfile, mã nguồn và hai model.
  Đặt `sdk: docker`, `app_port: 7860` trong front matter README của Space,
  biến `PORT=7860` và secret `FACE_API_KEY`. API trỏ
  `FACE_SERVICE_URL=https://<space-host>` và dùng cùng API key. Nếu Space yêu cầu
  lớp xác thực nền tảng, dùng gateway riêng để bổ sung credential đó.
  [Cấu hình Docker Spaces](https://huggingface.co/docs/hub/spaces-sdks-docker)
- **Cloudflare Pages cho web** đặt root directory `hrms-web`, build command
  `npm ci && npm run build`, output `dist`. Đặt `NODE_VERSION=24`,
  `VITE_USE_MOCK=false` và `VITE_API_BASE_URL=https://api.example.com/api`
  trong môi trường build. Thêm URL Pages/domain chính xác vào CORS của API và
  dùng nó cho link đặt lại mật khẩu. Vite chép `public/_redirects` vào
  `dist/`. Quy tắc `/reset-password / 200` phục vụ trang gốc và giữ URL cùng
  query `token` trong trình duyệt. Các route còn lại dùng SPA fallback mặc
  định của Pages. Giữ thư mục build không có `404.html` cấp gốc để Pages áp
  dụng fallback. [Cloudflare Pages build configuration](https://developers.cloudflare.com/pages/configuration/build-configuration/) · [Cloudflare Pages SPA routing](https://developers.cloudflare.com/pages/configuration/serving-pages/#single-page-application-spa-rendering)

Khi Render Free hoặc Hugging Face Spaces có chế độ ngủ sau thời gian không
hoạt động, lượt chấm công khuôn mặt đầu tiên có thể chậm hoặc hết thời gian chờ
trong lúc API khởi động hoặc face-service nạp model. Khi demo, gọi health của
từng dịch vụ dùng từ xa và đợi model được nạp trước lượt chấm công đầu tiên.
[Render Free](https://render.com/docs/free) · [Hugging Face Spaces sleep time](https://huggingface.co/docs/hub/spaces-gpus#set-a-custom-sleep-time)

Các lệnh build Docker độc lập tương ứng chạy từ gốc monorepo.

```bash
docker build -t hrms-api ./hrms-api
docker build -t hrms-face ./face-service
docker build -t hrms-web -f hrms-web/Dockerfile --build-arg VITE_API_BASE_URL=https://api.example.com/api .
```

Khi phát hành lên registry, dùng `docker buildx build --platform linux/amd64,linux/arm64 --push`
với cùng Dockerfile và build context, rồi gắn tag đầy đủ của registry.

## 4. Self-host + Cloudflare Tunnel

Đặt `CLOUDFLARE_TUNNEL_TOKEN`, `WEB_BIND_ADDRESS=127.0.0.1` và
`WEB_HTTP_PORT=8082`. Trong Cloudflare Zero Trust, định tuyến hostname công
khai tới `http://web:80`. Giữ `VITE_API_BASE_URL=/api`. [Cloudflare Tunnel](https://developers.cloudflare.com/tunnel/get-started/)

```bash
docker compose --env-file .env.prod -f docker-compose.prod.yml --profile db up -d --wait postgres
docker compose --env-file .env.prod -f docker-compose.prod.yml --profile db --profile web --profile face --profile tunnel up -d --build
```

Nginx ghi đè `X-Forwarded-For` theo IP kết nối. Muốn rate-limit theo IP người
dùng khi đi qua Tunnel, cấu hình `real_ip_header CF-Connecting-IP` và
`set_real_ip_from` chỉ cho IP hoặc mạng cô lập của connector đã xác minh.
Giữ dòng `proxy_set_header X-Forwarded-For $remote_addr;` sau khi bật real-IP.
[Nginx Real IP](https://nginx.org/en/docs/http/ngx_http_realip_module.html)

## 5. Hybrid Production

Dùng managed PostgreSQL với JDBC URL theo nhà cung cấp. API có thể chạy trên
VPS và web chạy trên Pages với URL API công khai qua HTTPS.
Để chỉ publish API qua gateway Compose, dùng cùng profile `web` và đặt domain
API lên Nginx. Đặt `VITE_API_BASE_URL=https://api.example.com/api` cho bản Pages,
đồng thời đặt `APP_FRONTEND_BASE_URL` và CORS theo domain Pages. Đặt
`FACE_SERVICE_URL` thành URL HTTPS của dịch vụ từ xa và
`FACE_SERVICE_API_KEY` thành khóa tương ứng. Profile `web` chạy Nginx và API.
Chỉ bật thêm profile `face` nếu dùng face-service cục bộ.

```bash
docker compose --env-file .env.prod -f docker-compose.prod.yml --profile web up -d --build
curl -fsS https://api.example.com/api/actuator/health
```

Nếu chuyển từ bản cài đã chạy face-service cục bộ, dừng riêng container cũ
sau khi API đã kết nối được với dịch vụ từ xa.

```bash
docker compose --env-file .env.prod -f docker-compose.prod.yml --profile face stop face-service
```

## Backup hằng ngày

Script dưới đây backup PostgreSQL trong profile `db` sang
`deploy/backups/hrms-db-*.sql.gz`, kiểm tra gzip trước khi đổi tên, và dọn các
bản của script cũ hơn 14 ngày. Managed DB dùng backup do nhà cung cấp quản lý.

```bash
bash deploy/scripts/backup-db.sh
```

Thêm vào crontab trên máy Linux có Docker và `gzip`. Với cron hỗ trợ
`CRON_TZ`, dùng cấu hình sau.

```cron
CRON_TZ=Asia/Ho_Chi_Minh
0 2 * * * /usr/bin/bash /opt/hrms/deploy/scripts/backup-db.sh >> /var/log/hrms-db-backup.log 2>&1
```

Nếu cron dùng timezone của host, đặt giờ tương đương 02:00 Việt Nam. Có thể
đặt `BACKUP_DIR` trỏ đến thư mục lưu riêng và `HRMS_ENV_FILE` nếu file biến
môi trường nằm ngoài repo. Chạy cron với cùng Compose project đang giữ DB.
