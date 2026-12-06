# 07 – Quản Lý Phiên Bản Model & Vòng Đời Enrollment (Model Versioning)

1. **Thông tin lưu trữ hiện tại (ERD 3.0):**
   - Bảng `employee_biometric_profiles` đã có: `model_version` (`VARCHAR(100)`), `embedding_dimension` (`INT`), `encryption_key_version` (`VARCHAR(50)`), `status` (`ACTIVE`, `REVOKED`, `EXPIRED`, `REPLACED`, `PURGED`).
   - Toàn bộ thay đổi trạng thái được ghi append-only vào `biometric_profile_history`.
2. **Kiểm tra tương thích khi xác minh:**
   - Spring Boot gửi `expected_model_version` (từ `profile.getModelVersion()`) sang Python `/internal/v1/face/verify`.
   - Python từ chối với `MODEL_VERSION_MISMATCH` (`400`) nếu `expected_model_version != active_model_version` — **tuyệt đối không** so sánh chéo 2 embedding khác model.
3. **Nâng cấp Model trong tương lai:**
   - Khi chuyển model (ví dụ từ `sface-2021dec` sang model mới), nhân viên giữ nguyên profile cũ ở trạng thái `REPLACED` khi thực hiện đăng ký lại (`enroll-image`), không tự động xóa/ghi đè lịch sử.
   - Nếu cần lưu thêm `preprocessing_version` và `threshold_version` ở mức DB, thực hiện bằng migration mới `V9__...` (không sửa `V1`–`V8`).
