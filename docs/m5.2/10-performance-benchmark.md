# 10 – Đánh Giá Hiệu Năng (Performance Benchmark)

## 1. Kết quả đo thực tế trên CPU local (không dùng weights ONNX)
Đo trực tiếp trên Python 3.11.9 (`face-service/.venv`):
- **Quality Gate Latency (`evaluate_face_quality` ảnh 320x320):** `0.323 ms` / ảnh (trung bình 100 lần).
- **Cosine Matching Latency (`cosine_match` 128-dim):** `0.0774 ms` / lần (trung bình 1000 lần).
- **Peak Traced Memory (Quality + Matching):** `0.76 MB`.

## 2. Các thông số cần đo khi gắn Model Weights thật (`NEEDS_VALIDATION`)
- `YuNet` Face Detection latency (CPU).
- `SFace` Alignment + Embedding extraction latency (CPU).
- Model loading time khi khởi động container và tổng RAM container (`mem_limit: 1g`).
- Concurrent request throughput (`uvicorn` workers).
- **Liveness Latency:** `NOT_IMPLEMENTED` (chưa có anti-spoofing model).

## 3. Khuyến nghị Timeout cho Spring Boot
- `FACE_SERVICE_TIMEOUT_MS=5000` (connect timeout tối đa 3000ms, read timeout 5000ms) — đủ cho CPU inference (~30–100ms) + network overhead nội bộ, tránh treo thread Tomcat khi Python gặp sự cố.
