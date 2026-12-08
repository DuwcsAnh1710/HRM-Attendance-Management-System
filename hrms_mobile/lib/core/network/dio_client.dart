import 'package:dio/dio.dart';

import '../config/app_config.dart';
import '../constants/api_endpoints.dart';
import '../error/app_failure.dart';
import '../storage/secure_storage_service.dart';

class DioClient {
  static const _sessionKey = 'hrmsSessionId';
  static const _retriedKey = 'retried';
  static const _publicAuthPaths = {
    ApiEndpoints.login,
    ApiEndpoints.refresh,
    '/auth/introspect',
  };
  static const _noRetryPaths = {
    ..._publicAuthPaths,
    ApiEndpoints.logout,
    '/auth/log-out',
  };

  final Dio dio;
  final Dio _refreshDio;
  final SecureStorageService _storage;
  ({String sessionId, Future<String?> result})? _refreshFlight;
  String? _signingOutSessionId;
  void Function()? onUnauthorized;

  DioClient(this._storage, {this.onUnauthorized, Dio? refreshDio})
    : dio = Dio(_options()),
      _refreshDio = refreshDio ?? Dio(_options()) {
    dio.interceptors.add(
      InterceptorsWrapper(onRequest: _authorize, onError: _retryUnauthorized),
    );
  }

  static BaseOptions _options() => BaseOptions(
    baseUrl: AppConfig.apiBaseUrl,
    connectTimeout: AppConfig.connectTimeout,
    receiveTimeout: AppConfig.receiveTimeout,
    headers: {'Content-Type': 'application/json', 'Accept': 'application/json'},
  );

  String _authPath(RequestOptions request) => request.uri.path
      .replaceFirst(RegExp(r'^/api(?=/)'), '')
      .replaceFirst(RegExp(r'/+$'), '');

  Future<void> _authorize(
    RequestOptions request,
    RequestInterceptorHandler handler,
  ) async {
    if (_publicAuthPaths.contains(_authPath(request))) {
      handler.next(request);
      return;
    }
    try {
      final session = await _storage.readSession();
      if (request.extra[_retriedKey] == true &&
          (session?.id != request.extra[_sessionKey] ||
              session?.id == _signingOutSessionId)) {
        handler.reject(
          DioException.requestCancelled(
            requestOptions: request,
            reason: 'Session changed before retry',
          ),
        );
        return;
      }
      if (session != null) {
        request.extra[_sessionKey] = session.id;
        request.headers['Authorization'] =
            'Bearer ${session.tokens.accessToken}';
      }
      handler.next(request);
    } catch (error, stack) {
      handler.reject(
        DioException(requestOptions: request, error: error, stackTrace: stack),
      );
    }
  }

  Future<void> _retryUnauthorized(
    DioException error,
    ErrorInterceptorHandler handler,
  ) async {
    final request = error.requestOptions;
    if (error.response?.statusCode != 401 ||
        request.extra[_retriedKey] == true ||
        request.cancelToken?.isCancelled == true ||
        _noRetryPaths.contains(_authPath(request))) {
      handler.next(error);
      return;
    }
    try {
      final token = await _recoverToken(request);
      if (token == null || request.cancelToken?.isCancelled == true) {
        handler.next(error);
        return;
      }
      final body = request.data;
      final response = await dio.fetch<dynamic>(
        request.copyWith(
          data: body is FormData ? body.clone() : body,
          headers: {...request.headers, 'Authorization': 'Bearer $token'},
          extra: {...request.extra, _retriedKey: true},
        ),
      );
      handler.resolve(response);
    } on DioException catch (retryError) {
      handler.reject(retryError);
    } catch (_) {
      handler.next(error);
    }
  }

  Future<String?> _recoverToken(RequestOptions request) async {
    final current = await _storage.readSession();
    if (current == null ||
        current.id != request.extra[_sessionKey] ||
        current.id == _signingOutSessionId) {
      return null;
    }
    final active = _refreshFlight;
    if (active != null && active.sessionId == current.id) return active.result;
    final access = current.tokens.accessToken;
    if (request.headers['Authorization'] != 'Bearer $access') return access;
    late final Future<String?> flight;
    flight = _rotate(current).whenComplete(() {
      if (identical(_refreshFlight?.result, flight)) _refreshFlight = null;
    });
    _refreshFlight = (sessionId: current.id, result: flight);
    return flight;
  }

  Future<String?> _rotate(StoredSession session) async {
    final latest = await _storage.readSession();
    if (latest == null ||
        latest.id != session.id ||
        latest.id == _signingOutSessionId) {
      return null;
    }
    if (latest.tokens.accessToken != session.tokens.accessToken) {
      return latest.tokens.accessToken;
    }
    final refreshToken = session.tokens.refreshToken;
    if (refreshToken != null) {
      try {
        final response = await _refreshDio.post<Map<String, dynamic>>(
          ApiEndpoints.refresh,
          data: {'refreshToken': refreshToken},
        );
        final tokens = _unwrap(
          response.data,
          (json) => SessionTokens.fromJson(json, requireRefresh: true),
        );
        return await _storage.replaceSession(session, tokens)
            ? tokens.accessToken
            : null;
      } catch (_) {
        // A failed or ambiguous rotation must never be retried with the old token.
      }
    }
    if (await _storage.clearSessionIfCurrent(session)) onUnauthorized?.call();
    return null;
  }

  Future<void> revokeSession() async {
    final session = await _storage.readSession();
    if (session == null) return;
    _signingOutSessionId = session.id;
    final active = _refreshFlight;
    if (active != null && active.sessionId == session.id) await active.result;
    final current = await _storage.readSession();
    if (current == null || current.id != session.id) return;
    final tokens = current.tokens;
    await _refreshDio.post<void>(
      ApiEndpoints.logout,
      data: tokens.refreshToken == null
          ? null
          : {'refreshToken': tokens.refreshToken},
      options: Options(
        headers: {'Authorization': 'Bearer ${tokens.accessToken}'},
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

  T _unwrap<T>(Map<String, dynamic>? body, T Function(Object? json) parser) {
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
