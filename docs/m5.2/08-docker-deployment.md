# 08 – Triển Khai Docker & Mạng Nội Bộ (Docker Deployment)

1. **Dockerfile (`face-service/Dockerfile`):**
   - Base image `python:3.11-slim`, chạy dưới non-root user `appuser`.
   - Cài đặt `libglib2.0-0`, `libgomp1`, `curl` phục vụ `opencv-python-headless` và `HEALTHCHECK`.
   - Không chứa secret hay model weights nhạy cảm trong image layer.
2. **Docker Compose (`docker-compose.yml`):**
   - Định nghĩa mạng nội bộ `hrms_internal` (`driver: bridge`).
   - Service `face-service` dùng `expose: ["8001"]` (không publish port ra host), giới hạn tài nguyên `mem_limit: 1g`, `cpus: 1.0`, `healthcheck` gọi `GET /internal/v1/health`.
   - Cấu hình toàn bộ qua biến môi trường (`.env` / `face-service/.env.example`): `FACE_API_KEY`, `MODEL_DIR`, `FACE_MATCH_THRESHOLD`, `LIVENESS_MODE`.
3. **Hướng mở rộng GPU:** Khi cần chạy GPU, chỉ cần đổi `Dockerfile` sang CUDA runtime và thêm `Device` provider trong `OpenCVSFaceProvider` / `InsightFaceProvider` mà không thay đổi Docker network hay Spring Boot API.
