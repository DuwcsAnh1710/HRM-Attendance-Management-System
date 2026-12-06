/// Standard `ApiResponse<T>` wrapper from `hrms-api`.
class ApiResponse<T> {
  final int code;
  final String? message;
  final T? result;

  const ApiResponse({
    required this.code,
    this.message,
    this.result,
  });

  bool get isSuccess => code == 1000;

  factory ApiResponse.fromJson(
    Map<String, dynamic> json,
    T Function(Object? json) fromJsonT,
  ) {
    return ApiResponse<T>(
      code: (json['code'] as num?)?.toInt() ?? 1000,
      message: json['message'] as String?,
      result: json['result'] == null ? null : fromJsonT(json['result']),
    );
  }
}
