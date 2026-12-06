import '../../shared/models/bootstrap_models.dart';
import '../constants/api_endpoints.dart';
import '../network/dio_client.dart';

class AuthRepository {
  final DioClient _client;

  AuthRepository(this._client);

  Future<String> login({
    required String email,
    required String password,
  }) async {
    return _client.post<String>(
      ApiEndpoints.login,
      data: {
        'username': email.trim(),
        'password': password,
      },
      parser: (json) {
        final map = json as Map<String, dynamic>;
        return map['token'] as String;
      },
    );
  }

  Future<MobileBootstrap> fetchBootstrap() async {
    return _client.get<MobileBootstrap>(
      ApiEndpoints.mobileBootstrap,
      parser: (json) => MobileBootstrap.fromJson(json as Map<String, dynamic>),
    );
  }

  Future<void> logout() async {
    await _client.post<void>(
      ApiEndpoints.logout,
      parser: (_) {},
    );
  }
}
