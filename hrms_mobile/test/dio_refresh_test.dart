import 'dart:async';
import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:hrms_mobile/core/network/dio_client.dart';
import 'package:hrms_mobile/core/storage/secure_storage_service.dart';

class _Adapter implements HttpClientAdapter {
  _Adapter(this.respond);

  final FutureOr<ResponseBody> Function(RequestOptions, String) respond;

  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    final body = await requestStream
        ?.cast<List<int>>()
        .transform(utf8.decoder)
        .join();
    return respond(options, body ?? '');
  }

  @override
  void close({bool force = false}) {}
}

ResponseBody _response(int status, {Object? result}) => ResponseBody.fromString(
  jsonEncode(status == 200 ? {'code': 1000, 'result': result} : {'code': 1006}),
  status,
  headers: {
    Headers.contentTypeHeader: [Headers.jsonContentType],
  },
);

ResponseBody _rotated() => _response(
  200,
  result: {'token': 'new-access', 'refreshToken': 'new-refresh'},
);

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  late SecureStorageService storage;
  late Dio refreshDio;
  late DioClient client;
  late int logoutCalls;

  setUp(() async {
    FlutterSecureStorage.setMockInitialValues({});
    storage = SecureStorageService();
    await storage.writeSession(
      const SessionTokens('old-access', 'old-refresh'),
    );
    logoutCalls = 0;
    refreshDio = Dio(BaseOptions(baseUrl: 'https://example.test/api'));
    client = DioClient(
      storage,
      refreshDio: refreshDio,
      onUnauthorized: () => logoutCalls++,
    );
  });

  tearDown(() {
    client.dio.close(force: true);
    refreshDio.close(force: true);
  });

  test(
    '401 rotates both tokens and retries the original method, body and query',
    () async {
      var refreshCalls = 0;
      final headers = <Object?>[];
      refreshDio.httpClientAdapter = _Adapter((request, body) {
        refreshCalls++;
        expect(request.path, '/auth/refresh');
        expect(request.headers['Authorization'], isNull);
        expect(jsonDecode(body), {'refreshToken': 'old-refresh'});
        return _rotated();
      });
      client.dio.httpClientAdapter = _Adapter((request, body) {
        headers.add(request.headers['Authorization']);
        expect(request.method, 'POST');
        expect(request.queryParameters, {'page': 3});
        expect(jsonDecode(body), {'message': 'preserved'});
        if (headers.length == 1) return _response(401);
        expect(request.extra['retried'], true);
        return _response(200, result: 'saved');
      });

      expect(
        await client.post<String>(
          '/protected',
          queryParameters: {'page': 3},
          data: {'message': 'preserved'},
          parser: (json) => json as String,
        ),
        'saved',
      );
      expect(headers, ['Bearer old-access', 'Bearer new-access']);
      final session = (await storage.readSession())!;
      expect(session.tokens.accessToken, 'new-access');
      expect(session.tokens.refreshToken, 'new-refresh');
      expect(refreshCalls, 1);
      expect(logoutCalls, 0);
    },
  );

  test('two simultaneous 401 responses share one refresh', () async {
    var refreshCalls = 0;
    final originalRequests = <String>{};
    final bothOriginals = Completer<void>();
    refreshDio.httpClientAdapter = _Adapter((request, body) async {
      refreshCalls++;
      await bothOriginals.future;
      return _rotated();
    });
    client.dio.httpClientAdapter = _Adapter((request, body) {
      if (request.headers['Authorization'] == 'Bearer old-access') {
        originalRequests.add(request.path);
        if (originalRequests.length == 2) bothOriginals.complete();
        return _response(401);
      }
      expect(request.headers['Authorization'], 'Bearer new-access');
      return _response(200, result: request.path);
    });

    final results = await Future.wait([
      client.get('/first', parser: (json) => json),
      client.get('/second', parser: (json) => json),
    ]);
    expect(results, ['/first', '/second']);
    expect(originalRequests, {'/first', '/second'});
    expect(refreshCalls, 1);
  });

  test(
    'refresh denial clears the token pair and signals logout once',
    () async {
      var refreshCalls = 0;
      refreshDio.httpClientAdapter = _Adapter((_, _) {
        refreshCalls++;
        return _response(401);
      });
      client.dio.httpClientAdapter = _Adapter((_, _) => _response(401));

      await expectLater(
        client.dio.get('/protected'),
        throwsA(isA<DioException>()),
      );
      expect(refreshCalls, 1);
      expect(await storage.readSession(), isNull);
      expect(logoutCalls, 1);
    },
  );

  test(
    'a late 401 uses the already rotated token and multipart is replayed',
    () async {
      var refreshCalls = 0;
      final uploadStarted = Completer<void>();
      final releaseUpload = Completer<void>();
      refreshDio.httpClientAdapter = _Adapter((_, _) {
        refreshCalls++;
        return _rotated();
      });
      client.dio.httpClientAdapter = _Adapter((request, body) async {
        if (request.path == '/upload') {
          expect(body, contains('upload payload'));
        }
        if (request.headers['Authorization'] == 'Bearer old-access') {
          if (request.path == '/upload') {
            uploadStarted.complete();
            await releaseUpload.future;
          }
          return _response(401);
        }
        expect(request.headers['Authorization'], 'Bearer new-access');
        return _response(200, result: 'ok');
      });

      final upload = client.dio.post(
        '/upload',
        data: FormData.fromMap({
          'file': MultipartFile.fromString(
            'upload payload',
            filename: 'sample.txt',
          ),
        }),
      );
      await uploadStarted.future;
      await client.dio.get('/fast');
      releaseUpload.complete();
      expect((await upload).statusCode, 200);
      expect(refreshCalls, 1);
    },
  );

  test(
    '401 on auth endpoints and on a request already retried never rotates again',
    () async {
      var refreshCalls = 0;
      refreshDio.httpClientAdapter = _Adapter((_, _) {
        refreshCalls++;
        return _rotated();
      });
      client.dio.httpClientAdapter = _Adapter((_, _) => _response(401));

      for (final path in [
        '/auth/log-in',
        '/auth/refresh',
        '/auth/logout',
        '/auth/log-out',
      ]) {
        await expectLater(client.dio.post(path), throwsA(isA<DioException>()));
      }
      expect(refreshCalls, 0);
      await expectLater(
        client.dio.get('/protected'),
        throwsA(isA<DioException>()),
      );
      expect(refreshCalls, 1);
    },
  );

  test(
    'a pending refresh cannot overwrite credentials from a new login',
    () async {
      final refreshStarted = Completer<void>();
      final releaseRefresh = Completer<void>();
      refreshDio.httpClientAdapter = _Adapter((_, _) async {
        refreshStarted.complete();
        await releaseRefresh.future;
        return _rotated();
      });
      client.dio.httpClientAdapter = _Adapter((_, _) => _response(401));

      final failed = expectLater(
        client.dio.get('/protected'),
        throwsA(isA<DioException>()),
      );
      await refreshStarted.future;
      await storage.writeSession(
        const SessionTokens('another-access', 'another-refresh'),
      );
      releaseRefresh.complete();
      await failed;
      expect(
        (await storage.readSession())?.tokens.refreshToken,
        'another-refresh',
      );
      expect(logoutCalls, 0);
    },
  );
}
