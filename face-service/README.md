# HRMS Python Face Service (M5.2)

Internal-only FastAPI Computer Vision service for 1:1 face enrollment & verification.

## Architecture Constraints
- **Internal only:** Never expose to the public Internet or Mobile App directly. Only Spring Boot (`hrms-api`) calls this service over the internal Docker network with `X-API-Key`.
- **Stateless:** Does not connect to PostgreSQL, does not store biometric profiles, and does not write images or embeddings to disk or logs.
- **Models & Licenses:**
  - `face_detection_yunet_2023mar.onnx` (MIT License) — `opencv/opencv_zoo`
  - `face_recognition_sface_2021dec.onnx` (Apache-2.0 License) — `opencv/opencv_zoo`

## Liveness Limitation
`HonestPlaceholderLivenessDetector` does **not** fake liveness. When `require_liveness=true`, it returns `NOT_IMPLEMENTED` (`liveness_passed=false`) until a verified anti-spoofing ONNX model is integrated.

## Setup & Local Run
1. Download the official ONNX weights into `models/`:
   - `face_detection_yunet_2023mar.onnx` from `https://github.com/opencv/opencv_zoo/tree/main/models/face_detection_yunet`
   - `face_recognition_sface_2021dec.onnx` from `https://github.com/opencv/opencv_zoo/tree/main/models/face_recognition_sface`
2. Configure `.env` from `.env.example`.
3. Run tests:
   ```bash
   pytest -v
   ```
4. Start service:
   ```bash
   uvicorn app.main:app --host 0.0.0.0 --port 8001
   ```
