const ERROR_CODE_VI = {
  1001: 'Dữ liệu gửi lên chưa hợp lệ. Vui lòng kiểm tra lại.',
  1002: 'Tài khoản hoặc mật khẩu chưa đúng. Vui lòng thử lại.',
  1003: 'Tài khoản đã tồn tại.',
  1004: 'Tên đăng nhập cần tối thiểu 3 ký tự.',
  1005: 'Mật khẩu cần tối thiểu 8 ký tự.',
  1006: 'Tài khoản hoặc mật khẩu chưa đúng. Vui lòng thử lại.',
  1007: 'Tài khoản đã bị vô hiệu hóa. Liên hệ Admin để được hỗ trợ.',
  1008: 'Không tìm thấy hồ sơ nhân viên.',
  1009: 'Mã nhân viên hoặc email đã tồn tại trong hệ thống.',
  1010: 'Bạn không có quyền thực hiện thao tác này.',
  1011: 'Không tìm thấy phòng ban.',
  1012: 'Mã phòng ban hoặc tên phòng ban đã tồn tại.',
  1013: 'Không tìm thấy chức vụ.',
  1014: 'Mã chức vụ hoặc tên chức vụ đã tồn tại.',
  1015: 'Ngày nghỉ việc phải sau ngày vào làm.',
  1016: 'Trạng thái nhân viên không hợp lệ.',
  1017: 'Không tìm thấy ca làm việc.',
  1018: 'Mã ca làm việc đã tồn tại.',
  1019: 'Ca làm việc đang được phân công, không thể vô hiệu hóa.',
  1025: 'Nhân viên đã có phân ca trùng thời gian.',
  1026: 'Không tìm thấy phân công ca làm việc.',
  1027: 'Khoảng thời gian không hợp lệ.',
  1029: 'Bạn chưa được phân ca làm việc trong ngày hôm nay.',
  1030: 'Chưa có chính sách chấm công đang hiệu lực.',
  1031: 'Chính sách chấm công chưa cấu hình địa điểm hợp lệ.',
  1032: 'Không tìm thấy địa điểm làm việc.',
  1033: 'Độ chính xác GPS vượt quá ngưỡng cho phép.',
  1034: 'Vị trí hiện tại nằm ngoài phạm vi địa điểm chấm công.',
  1035: 'Bạn đã check-in cho ca làm việc này rồi.',
  1036: 'Bạn đã check-out cho ca làm việc này rồi.',
  1037: 'Bạn cần check-in trước khi check-out.',
  1038: 'Không tìm thấy bản ghi chấm công.',
  1039: 'Không tìm thấy yêu cầu điều chỉnh chấm công.',
  1040: 'Yêu cầu điều chỉnh chấm công đã được xử lý trước đó.',
  1041: 'Quyết định phải là Phê duyệt hoặc Từ chối.',
  1049: 'Chính sách hiện tại yêu cầu xác thực khuôn mặt.',
  1050: 'Xác thực khuôn mặt không khớp.',
  1051: 'Dịch vụ xác thực khuôn mặt chưa được tích hợp.',
  1052: 'Dịch vụ xác thực khuôn mặt đang tạm gián đoạn.',
  1053: 'Thao tác quá nhanh, vui lòng chờ 30 giây trước khi thử lại.',
  1054: 'Yêu cầu chấm công bị trùng lặp.',
  1055: 'Không tìm thấy loại nghỉ phép.',
  1056: 'Không tìm thấy đơn nghỉ phép.',
  1057: 'Bạn đã có đơn nghỉ phép chờ duyệt hoặc đã duyệt trùng ngày này.',
  1058: 'Đơn nghỉ phép đã được xử lý hoặc đã hủy trước đó.',
  1059: 'Chưa có hạn mức nghỉ phép cho năm nay; vui lòng liên hệ HR/Admin.',
  1060: 'Số ngày phép còn lại không đủ.',
  1061: 'Buổi nghỉ không hợp lệ.',
  1062: 'Không có ngày làm việc theo phân ca trong khoảng thời gian đã chọn.',
  1063: 'Ảnh khuôn mặt bị thiếu, sai định dạng hoặc không được hỗ trợ.',
  1064: 'Ảnh khuôn mặt vượt quá dung lượng tối đa cho phép.',
  1065: 'Không phát hiện khuôn mặt trong ảnh.',
  1066: 'Phát hiện nhiều khuôn mặt; chỉ cho phép một khuôn mặt.',
  1067: 'Chất lượng ảnh khuôn mặt chưa đạt yêu cầu sinh trắc học.',
  1068: 'Xác thực người thật (liveness) không đạt.',
  1069: 'Phiên bản mô hình sinh trắc học không tương thích; cần đăng ký lại.',
  1070: 'Không tìm thấy vai trò.',
  1071: 'Mã phòng ban không đúng định dạng UUID.',
  1072: 'Trường sắp xếp nhân viên không được hỗ trợ.',
  1073: 'Mã quản lý không đúng định dạng UUID.',
  1074: 'Dữ liệu yêu cầu bị thiếu hoặc không hợp lệ.',
  1075: 'Mã địa điểm làm việc đã tồn tại.',
  1076: 'Địa điểm đang được gắn với chính sách GPS đang hiệu lực, không thể tạm ngưng.',
  1077: 'Không tìm thấy chính sách chấm công.',
  1078: 'Mã chính sách chấm công đã tồn tại.',
  1079: 'Khoảng thời gian hiệu lực bị trùng với chính sách chấm công đang hoạt động khác.',
  1080: 'Yêu cầu kiểm tra liveness bắt buộc phải bật xác thực khuôn mặt.',
  1081: 'Mỗi địa điểm làm việc chỉ được xuất hiện một lần trong danh sách geofence.',
  1082: 'Địa điểm geofence phải đang hoạt động và có đủ tọa độ GPS.',
  1083: 'Kỳ báo cáo không hợp lệ.',
  1084: 'Không tìm thấy thiết bị đăng ký.',
  1085: 'Trạng thái thiết bị chỉ chấp nhận Đang hoạt động (ACTIVE) hoặc Đã khóa (LOCKED).',
  1086: 'Thiết bị đã bị thu hồi, không thể kích hoạt lại.',
  1087: 'Dữ liệu danh sách quyền gửi lên không hợp lệ.',
  1088: 'Một hoặc nhiều mã quyền không tồn tại trong hệ thống.',
  1089: 'Vai trò ADMIN bắt buộc phải giữ quyền RBAC_MANAGE.',
  1090: 'Số CCCD phải gồm đúng 12 chữ số.',
  1091: 'Số CCCD này đã được gán cho nhân viên khác.',
  1092: 'Thẻ CCCD đã hết hạn sử dụng.',
  1093: 'Thông tin CCCD không khớp với hồ sơ nhân viên. Vui lòng liên hệ HR.',
  1094: 'Giới tính trong dữ liệu CCCD không hợp lệ.',
  1095: 'Mã băm tài liệu chip CCCD không hợp lệ (yêu cầu SHA-256).',
  9999: 'Hệ thống đang gặp lỗi. Vui lòng thử lại sau.',
};

export function mapApiErrorMessage(code, rawMessage, httpStatus) {
  if (code && ERROR_CODE_VI[code]) {
    return ERROR_CODE_VI[code];
  }
  if (httpStatus === 401) {
    return 'Phiên đăng nhập không hợp lệ hoặc đã hết hạn.';
  }
  if (httpStatus === 403) {
    return 'Bạn không có quyền truy cập chức năng này.';
  }
  if (httpStatus === 404) {
    return 'Không tìm thấy dữ liệu yêu cầu.';
  }
  if (httpStatus >= 500) {
    return 'Máy chủ đang gặp sự cố. Vui lòng thử lại sau.';
  }
  return rawMessage || 'Đã xảy ra lỗi không xác định. Vui lòng thử lại.';
}
