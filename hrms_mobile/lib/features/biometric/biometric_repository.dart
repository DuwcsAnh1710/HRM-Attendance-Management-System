import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/auth/session_provider.dart';
import '../../core/constants/api_endpoints.dart';
import '../../core/error/app_failure.dart';
import '../../core/network/dio_client.dart';
import 'biometric_models.dart';

final biometricRepositoryProvider = Provider<BiometricRepository>((ref) {
  return BiometricRepository(ref.watch(dioClientProvider));
});

class BiometricRepository {
  final DioClient _client;

  BiometricRepository(this._client);

  Future<List<BiometricConsentItem>> getMyConsents() {
    return _client.get<List<BiometricConsentItem>>(
      ApiEndpoints.biometricConsent,
      parser: (json) => (json as List)
          .map((e) => BiometricConsentItem.fromJson(e as Map<String, dynamic>))
          .toList(),
    );
  }

  Future<BiometricConsentItem> recordConsent({String purpose = 'attendance_checkin'}) {
    return _client.post<BiometricConsentItem>(
      ApiEndpoints.biometricConsent,
      data: {'purpose': purpose},
      parser: (json) => BiometricConsentItem.fromJson(json as Map<String, dynamic>),
    );
  }

  Future<BiometricConsentItem> withdrawConsent() {
    return _client.delete<BiometricConsentItem>(
      ApiEndpoints.biometricConsent,
      parser: (json) => BiometricConsentItem.fromJson(json as Map<String, dynamic>),
    );
  }

  Future<BiometricProfileItem?> getActiveProfileOrNull() async {
    try {
      return await _client.get<BiometricProfileItem>(
        ApiEndpoints.biometricProfile,
        parser: (json) => BiometricProfileItem.fromJson(json as Map<String, dynamic>),
      );
    } on AppFailure catch (e) {
      if (e.apiCode == 1043) return null; // BIOMETRIC_PROFILE_NOT_FOUND
      rethrow;
    }
  }

  Future<void> revokeProfile(String profileId, {String reason = 'owner request'}) {
    return _client.post<void>(
      '${ApiEndpoints.biometricProfile}/$profileId/revoke',
      queryParameters: {'reason': reason},
      parser: (_) {},
    );
  }

  Future<Map<String, dynamic>> enrollImage(
    Uint8List imageBytes, {
    bool requireLiveness = false,
  }) {
    final formData = FormData.fromMap({
      'image': MultipartFile.fromBytes(
        imageBytes,
        filename: 'face.jpg',
        contentType: DioMediaType.parse('image/jpeg'),
      ),
      'requireLiveness': requireLiveness.toString(),
    });
    return _client.postMultipart<Map<String, dynamic>>(
      ApiEndpoints.biometricEnrollImage,
      formData: formData,
      parser: (json) => json as Map<String, dynamic>,
    );
  }
}
