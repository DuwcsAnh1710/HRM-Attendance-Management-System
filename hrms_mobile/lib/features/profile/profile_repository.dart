import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/auth/session_provider.dart';
import '../../core/constants/api_endpoints.dart';
import '../../core/network/dio_client.dart';
import 'cccd_identity.dart';

final profileRepositoryProvider = Provider<ProfileRepository>((ref) {
  return ProfileRepository(ref.watch(dioClientProvider));
});

class ProfileRepository {
  final DioClient _client;

  ProfileRepository(this._client);

  Future<void> updateIdentityFromNfc(CccdIdentity identity) {
    return _client.post<void>(
      ApiEndpoints.nfcIdentity,
      data: identity.toRequest(),
      parser: (_) {},
    );
  }

  Future<void> changePassword({
    required String oldPassword,
    required String newPassword,
  }) {
    return _client.post<void>(
      ApiEndpoints.changePassword,
      data: {
        'oldPassword': oldPassword,
        'newPassword': newPassword,
      },
      parser: (_) {},
    );
  }
}
