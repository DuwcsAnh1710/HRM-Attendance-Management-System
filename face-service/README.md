# HRMS Face Service

Dịch vụ FastAPI cho đăng ký và đối sánh khuôn mặt 1:1. YuNet phát hiện khuôn mặt và SFace tạo embedding. Spring Boot gọi các endpoint xử lý qua `X-API-Key`; dữ liệu hồ sơ sinh trắc học do API quản lý. Face-service xử lý ảnh trong bộ nhớ và không kết nối PostgreSQL.

## Model ONNX

Đặt hai file trọng số thực vào `models/` trước khi dùng đối sánh hoặc build image cho môi trường cần model.

- [YuNet `face_detection_yunet_2023mar.onnx`](https://github.com/opencv/opencv_zoo/tree/main/models/face_detection_yunet)
- [SFace `face_recognition_sface_2021dec.onnx`](https://github.com/opencv/opencv_zoo/tree/main/models/face_recognition_sface)

`GET /internal/v1/health` cho biết `model_loaded`. Docker health check yêu cầu giá trị này là `true`. Hai endpoint xử lý chính là `POST /internal/v1/face/enroll` và `POST /internal/v1/face/verify`.

## Chạy local

Chạy Python 3.11 trong một môi trường ảo. Khi chạy trực tiếp từ thư mục `face-service`, sao chép `.env.example` thành `.env` và điền `FACE_API_KEY`. `FACE_SERVICE_API_KEY` của backend phải dùng cùng giá trị.

```sh
python -m pip install -r requirements.txt
python -m uvicorn app.main:app --host 127.0.0.1 --port 8001
```

Khi dùng Docker Compose, điền `FACE_API_KEY` trong `.env` ở thư mục gốc cho development hoặc `FACE_SERVICE_API_KEY` trong `.env.prod` cho production. Compose truyền khóa vào cả hai dịch vụ. Image nhận `PORT` và mặc định dùng 8001.

## Kiểm thử và giới hạn

```sh
python -m pytest -ra
```

Bộ test kiểm tra xác thực dịch vụ, giới hạn ảnh, trường hợp không có hoặc có nhiều khuôn mặt, chất lượng và đối sánh. Test ONNX chạy khi có hai file weights. Liveness hiện trả `NOT_IMPLEMENTED` và `liveness_passed=false`; API sẽ chưa xác minh được luồng yêu cầu liveness. Dùng mạng riêng hoặc cổng mạng được bảo vệ để API gọi dịch vụ.

Ngày 08/12/2026, pytest đạt 7/7 trên image Python 3.11, gồm bài nạp model ONNX thật. Bài E2E Spring Boot gọi face-service cũng đạt riêng trên PostgreSQL trắng.

Xem [hợp đồng API nội bộ](../docs/m5.2/04-python-api-contract.md) và [hướng dẫn deploy](../deploy/DEPLOY.md).
