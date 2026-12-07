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
