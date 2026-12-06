import 'package:dio/dio.dart';

/// Domain-level error mapped from HTTP responses and Backend `ErrorCode`.
class AppFailure implements Exception {
  final int? statusCode;
  final int? apiCode;
  final String message;

  const AppFailure({
    this.statusCode,
    this.apiCode,
    required this.message,
  });

  bool get isUnauthorized => statusCode == 401 || apiCode == 1006;
  bool get isAccountDisabled => apiCode == 1007;
  bool get isForbidden => statusCode == 403 || apiCode == 1010;

  factory AppFailure.fromDioException(DioException error) {
    final response = error.response;
    if (response != null && response.data is Map<String, dynamic>) {
      final data = response.data as Map<String, dynamic>;
      final apiCode = data['code'] as int?;
      final message = (data['message'] as String?) ??
          _fallbackMessage(response.statusCode, apiCode);
      return AppFailure(
        statusCode: response.statusCode,
        apiCode: apiCode,
        message: message,
      );
    }

    switch (error.type) {
      case DioExceptionType.connectionTimeout:
      case DioExceptionType.sendTimeout:
      case DioExceptionType.receiveTimeout:
        return const AppFailure(message: 'Kết nối máy chủ quá thời gian. Vui lòng thử lại.');
      case DioExceptionType.connectionError:
        return const AppFailure(message: 'Không thể kết nối đến máy chủ. Kiểm tra kết nối mạng.');
      default:
        return AppFailure(
          statusCode: response?.statusCode,
          message: _fallbackMessage(response?.statusCode, null),
        );
    }
  }

  static String _fallbackMessage(int? statusCode, int? apiCode) {
    if (apiCode == 1007) return 'Tài khoản nhân viên đã bị vô hiệu hóa.';
    if (statusCode == 401 || apiCode == 1006) {
      return 'Phiên đăng nhập không hợp lệ hoặc đã hết hạn.';
    }
    if (statusCode == 403 || apiCode == 1010) {
      return 'Bạn không có quyền thực hiện thao tác này.';
    }
    return 'Đã xảy ra lỗi không xác định. Vui lòng thử lại.';
  }

  @override
  String toString() => 'AppFailure(statusCode: $statusCode, apiCode: $apiCode, message: $message)';
}
