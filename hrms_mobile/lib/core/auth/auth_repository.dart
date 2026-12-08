import '../../shared/models/bootstrap_models.dart';
import '../constants/api_endpoints.dart';
import '../network/dio_client.dart';
import '../storage/secure_storage_service.dart';

class AuthRepository {
  final DioClient _client;

  AuthRepository(this._client);

  Future<SessionTokens> login({
    required String email,
    required String password,
  }) async {
    return _client.post<SessionTokens>(
      ApiEndpoints.login,
      data: {'username': email.trim(), 'password': password},
      parser: SessionTokens.fromJson,
    );
  }

  Future<MobileBootstrap> fetchBootstrap() async {
    return _client.get<MobileBootstrap>(
      ApiEndpoints.mobileBootstrap,
      parser: (json) => MobileBootstrap.fromJson(json as Map<String, dynamic>),
    );
  }

  Future<void> logout() => _client.revokeSession();
}
