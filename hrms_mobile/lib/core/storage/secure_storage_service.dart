import 'package:flutter_secure_storage/flutter_secure_storage.dart';

/// Stores authentication tokens in Android Keystore / iOS Keychain.
/// Never stores tokens in plaintext SharedPreferences / UserDefaults.
class SecureStorageService {
  static const _tokenKey = 'hrms_access_token';

  final FlutterSecureStorage _storage;

  SecureStorageService({FlutterSecureStorage? storage})
      : _storage = storage ??
            const FlutterSecureStorage(
              aOptions: AndroidOptions(encryptedSharedPreferences: true),
              iOptions: IOSOptions(
                accessibility: KeychainAccessibility.first_unlock_this_device,
              ),
            );

  Future<String?> readToken() => _storage.read(key: _tokenKey);

  Future<void> writeToken(String token) => _storage.write(key: _tokenKey, value: token);

  Future<void> clearToken() => _storage.delete(key: _tokenKey);
}
