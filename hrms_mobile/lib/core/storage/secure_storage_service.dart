import 'dart:convert';
import 'dart:math';

import 'package:flutter_secure_storage/flutter_secure_storage.dart';

class SessionTokens {
  const SessionTokens(this.accessToken, this.refreshToken);

  final String accessToken;
  final String? refreshToken;

  factory SessionTokens.fromJson(Object? json, {bool requireRefresh = false}) {
    if (json is Map<String, dynamic>) {
      final access = json['token'];
      final refresh = json['refreshToken'];
      if (access is String &&
          access.isNotEmpty &&
          (refresh == null
              ? !requireRefresh
              : refresh is String && refresh.isNotEmpty)) {
        return SessionTokens(access, refresh as String?);
      }
    }
    throw const FormatException('Invalid authentication response');
  }
}

class StoredSession {
  const StoredSession(this.id, this.tokens);

  final String id;
  final SessionTokens tokens;
}

/// Stores authentication tokens in Android Keystore / iOS Keychain.
/// Never stores tokens in plaintext SharedPreferences / UserDefaults.
class SecureStorageService {
  static const _tokenKey = 'hrms_access_token';

  final FlutterSecureStorage _storage;
  Future<void> _pending = Future.value();

  SecureStorageService({FlutterSecureStorage? storage})
    : _storage =
          storage ??
          const FlutterSecureStorage(
            aOptions: AndroidOptions(encryptedSharedPreferences: true),
            iOptions: IOSOptions(
              accessibility: KeychainAccessibility.first_unlock_this_device,
            ),
          );

  Future<String?> readToken() async =>
      (await readSession())?.tokens.accessToken;

  Future<void> writeToken(String token) =>
      writeSession(SessionTokens(token, null));

  Future<StoredSession?> readSession() => _serialized(_read);

  Future<void> writeSession(SessionTokens tokens) => _serialized(() {
    final random = Random.secure();
    final id = base64UrlEncode(List.generate(16, (_) => random.nextInt(256)));
    return _write(id, tokens);
  });

  Future<void> clearToken() =>
      _serialized(() => _storage.delete(key: _tokenKey));

  Future<bool> replaceSession(StoredSession expected, SessionTokens tokens) =>
      _serialized(() async {
        if (!await _matches(expected)) return false;
        await _write(expected.id, tokens);
        return true;
      });

  Future<bool> clearSessionIfCurrent(StoredSession expected) =>
      _serialized(() async {
        if (!await _matches(expected)) return false;
        await _storage.delete(key: _tokenKey);
        return true;
      });

  Future<T> _serialized<T>(Future<T> Function() action) {
    final result = _pending.then((_) => action());
    _pending = result.then<void>((_) {}, onError: (Object _, StackTrace __) {});
    return result;
  }

  Future<StoredSession?> _read() async {
    final raw = await _storage.read(key: _tokenKey);
    if (raw == null || raw.isEmpty) return null;
    if (!raw.startsWith('{')) {
      return StoredSession(raw, SessionTokens(raw, null));
    }
    final Object? data = jsonDecode(raw);
    if (data is! Map<String, dynamic> || data['id'] is! String) return null;
    return StoredSession(data['id'] as String, SessionTokens.fromJson(data));
  }

  Future<bool> _matches(StoredSession expected) async {
    final current = await _read();
    return current?.id == expected.id &&
        current?.tokens.accessToken == expected.tokens.accessToken;
  }

  Future<void> _write(String id, SessionTokens tokens) => _storage.write(
    key: _tokenKey,
    value: jsonEncode({
      'id': id,
      'token': tokens.accessToken,
      'refreshToken': tokens.refreshToken,
    }),
  );
}
