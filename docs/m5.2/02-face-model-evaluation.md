# 02 – Đánh Giá & Lựa Chọn Face Recognition Model

## 1. So sánh các phương án Model

| Tiêu chí | InsightFace (`buffalo_l` / `buffalo_sc`) | DeepFace (`serengil/deepface`) | OpenCV Zoo (`YuNet` + `SFace`) |
|---|---|---|---|
| **License mã nguồn** | MIT License | MIT License | Apache-2.0 / MIT License |
| **License Model Weights** | **Non-commercial research only** (cần mua license riêng nếu dùng thương mại) | Tùy backbone (VGG-Face non-commercial; ArcFace từ InsightFace) | **YuNet: MIT License**<br>**SFace (`face_recognition_sface_2021dec.onnx`): Apache-2.0 License** |
| **Sử dụng thương mại** | Không miễn phí (rủi ro pháp lý nếu dùng thương mại không phép) | Phụ thuộc backbone | **Được phép hoàn toàn (MIT + Apache-2.0)** |
| **Chất lượng nhận diện** | Rất cao (LFW ~99.7%+, 512-dim ArcFace) | Khá – Cao tùy backbone | Cao (LFW ~99.60% với SFace, 128-dim L2-normalized) |
| **Chạy trên CPU** | Tốt (qua `onnxruntime`) | Chậm hơn (TensorFlow/Keras nặng) | **Rất nhanh** (`cv2.FaceDetectorYN` + `cv2.FaceRecognizerSF` tối ưu C++ trên CPU) |
| **Dung lượng Model** | `buffalo_l`: ~280 MB; `buffalo_sc`: ~15 MB | ~500 MB – 2 GB (kèm TF) | **YuNet: ~230 KB; SFace: ~37 MB** (tổng < 38 MB) |
| **Thời gian inference CPU (ước lượng)** | ~50–150 ms/ảnh | ~200–800 ms/ảnh | **~25–80 ms/ảnh** (Detection + Align + Embedding) |
| **Đóng gói Docker** | Trung bình (~700 MB – 1 GB) | Nặng (> 2 GB) | **Nhẹ (~350–450 MB)** với `opencv-python-headless` |
| **Nguồn tải chính thức** | `github.com/deepinsight/insightface` | `github.com/serengil/deepface` | `github.com/opencv/opencv_zoo` (`models/face_detection_yunet`, `models/face_recognition_sface`) |

---

## 2. Quyết định kỹ thuật (Model Selection)

- **Lựa chọn mặc định cho M5.2:** **OpenCV Zoo `YuNet` (`face_detection_yunet_2023mar.onnx`, MIT) + `SFace` (`face_recognition_sface_2021dec.onnx`, Apache-2.0)**.
- **Căn cứ lựa chọn:**
  1. **An toàn bản quyền thương mại 100%:** Cả code và model weights đều là MIT / Apache-2.0.
  2. **Nhẹ & nhanh trên CPU:** Tổng dung lượng model < 38 MB, không cần GPU, không cần TensorFlow/PyTorch cồng kềnh.
  3. **Tích hợp sẵn Face Alignment chuẩn:** `cv2.FaceRecognizerSF.alignCrop()` căn chỉnh khuôn mặt theo 5 điểm landmark từ `YuNet` trước khi trích xuất embedding 128 chiều.
- **Khả năng mở rộng (`FaceModelProvider` Interface):**
  - Toàn bộ logic model được đặt sau abstract interface `FaceModelProvider` (`app/providers/base.py`).
  - Trong tương lai, nếu doanh nghiệp mua license thương mại InsightFace hoặc triển khai GPU server, chỉ cần thêm `InsightFaceProvider` mà không sửa API hay Spring Boot.

---

## 3. Đánh giá Liveness Detection (Anti-Spoofing)

- **Phân biệt rõ 4 bước độc lập:**
  1. **Face Detection (`YuNet`):** Phát hiện số lượng khuôn mặt (`0`, `1`, `> 1`), bounding box và 5 landmarks.
  2. **Face Quality Check:** Kiểm tra kích thước khuôn mặt tối thiểu, độ sắc nét (Laplacian variance), độ sáng & phân bố histogram (thiếu sáng/chói lóa), và độ cân đối góc mặt từ 5 landmarks (yaw/roll ước lượng).
  3. **Liveness Detection (`FaceLivenessDetector` interface):**
     - Hiện tại chưa tích hợp model Anti-Spoofing chuyên dụng (như MiniFASNet/Silent-Face-Anti-Spoofing — vốn cũng gắn license thương mại cần xác minh riêng hoặc cần ONNX model đã benchmark).
     - **Chính sách tuân thủ nguyên tắc 13:** Không giả lập Liveness thành công! `LivenessService` trả về trạng thái `NOT_IMPLEMENTED` khi chính sách yêu cầu `require_liveness = true`, hoặc chỉ chạy passive/policy check khi `require_liveness = false`.
  4. **Face Matching:** Cosine similarity trên vector L2-normalized (`dot(A, B) / (||A|| * ||B||)`), có kiểm tra `NaN/Inf`, dimension, `model_version` compatibility, và ngưỡng cấu hình từ biến môi trường (`FACE_MATCH_THRESHOLD`, `THRESHOLD_VERSION`).
