import 'package:dio/dio.dart';

import '../config/app_config.dart';
import '../error/app_failure.dart';
import '../storage/secure_storage_service.dart';

class DioClient {
  final Dio dio;
  final SecureStorageService _storage;
  void Function()? onUnauthorized;

  DioClient(this._storage, {this.onUnauthorized})
      : dio = Dio(
          BaseOptions(
            baseUrl: AppConfig.apiBaseUrl,
            connectTimeout: AppConfig.connectTimeout,
            receiveTimeout: AppConfig.receiveTimeout,
            headers: {
              'Content-Type': 'application/json',
              'Accept': 'application/json',
            },
          ),
        ) {
    dio.interceptors.add(
      InterceptorsWrapper(
        onRequest: (options, handler) async {
          final token = await _storage.readToken();
          if (token != null && token.isNotEmpty) {
            options.headers['Authorization'] = 'Bearer $token';
          }
          handler.next(options);
        },
        onError: (error, handler) async {
          if (error.response?.statusCode == 401) {
            await _storage.clearToken();
            onUnauthorized?.call();
          }
          handler.next(error);
        },
      ),
    );
  }

  Future<T> get<T>(
    String path, {
    Map<String, dynamic>? queryParameters,
    required T Function(Object? json) parser,
  }) async {
    try {
      final response = await dio.get<Map<String, dynamic>>(
        path,
        queryParameters: queryParameters,
      );
      return _unwrap(response.data, parser);
    } on DioException catch (e) {
      throw AppFailure.fromDioException(e);
    }
  }

  Future<T> post<T>(
    String path, {
    Object? data,
    Map<String, dynamic>? queryParameters,
    required T Function(Object? json) parser,
  }) async {
    try {
      final response = await dio.post<Map<String, dynamic>>(
        path,
        data: data,
        queryParameters: queryParameters,
      );
      return _unwrap(response.data, parser);
    } on DioException catch (e) {
      throw AppFailure.fromDioException(e);
    }
  }

  Future<T> postMultipart<T>(
    String path, {
    required FormData formData,
    required T Function(Object? json) parser,
  }) async {
    try {
      final response = await dio.post<Map<String, dynamic>>(
        path,
        data: formData,
        options: Options(contentType: 'multipart/form-data'),
      );
      return _unwrap(response.data, parser);
    } on DioException catch (e) {
      throw AppFailure.fromDioException(e);
    }
  }

  Future<T> delete<T>(
    String path, {
    Map<String, dynamic>? queryParameters,
    required T Function(Object? json) parser,
  }) async {
    try {
      final response = await dio.delete<Map<String, dynamic>>(
        path,
        queryParameters: queryParameters,
      );
      return _unwrap(response.data, parser);
    } on DioException catch (e) {
      throw AppFailure.fromDioException(e);
    }
  }

  T _unwrap<T>(
    Map<String, dynamic>? body,
    T Function(Object? json) parser,
  ) {
    if (body == null) {
      throw const AppFailure(message: 'Phản hồi từ máy chủ không hợp lệ.');
    }
    final code = (body['code'] as num?)?.toInt() ?? 1000;
    if (code != 1000) {
      throw AppFailure(
        apiCode: code,
        message: (body['message'] as String?) ?? 'Yêu cầu thất bại (mã $code).',
      );
    }
    return parser(body['result']);
  }
}
