# 06 – Bảo Mật & Quyền Riêng Tư (Security & Privacy)

1. **Cách ly mạng:** Python Face Service chỉ mở port `8001` trên Docker network `hrms_internal` (`expose`, không `ports`), không kết nối PostgreSQL, không tiếp nhận request trực tiếp từ Mobile App.
2. **Xác thực nội bộ:** Header `X-API-Key` so sánh bằng `hmac.compare_digest` (constant-time), cấm truyền key qua query string, không ghi vào log. Sẵn sàng nâng cấp lên mTLS ở reverse proxy / service mesh.
3. **Bảo vệ dữ liệu sinh trắc học:**
   - Embedding trong DB được mã hóa bằng **AES-256-GCM** (`BiometricCryptoService`) với nonce 12-byte ngẫu nhiên.
   - Reference embedding chỉ giải mã tạm thời trong bộ nhớ Spring Boot (`Arrays.fill(..., 0)` trong `finally`), không lưu xuống ổ đĩa ở cả Spring Boot lẫn Python.
   - Ảnh khuôn mặt kiểm tra MIME, kích thước (`<= 5MB`), số pixel tối đa (`16MP` chống decompression bomb) và giải phóng tham chiếu ngay sau xử lý.
   - Không ghi ảnh, embedding hay key vào bất kỳ log nào.
4. **Consent & Quyền từ chối:** Mọi lần enroll và punch đều kiểm tra `BiometricConsent` (`RECORDED`); thu hồi consent tự động `REVOKED` profile đang hoạt động.
