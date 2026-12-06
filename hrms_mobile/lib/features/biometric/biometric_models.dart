class BiometricConsentItem {
  final String consentId;
  final String purpose;
  final String policyVersion;
  final String consentStatus;
  final String? consentedAt;
  final String? withdrawnAt;
  final String? recordedAt;

  const BiometricConsentItem({
    required this.consentId,
    required this.purpose,
    required this.policyVersion,
    required this.consentStatus,
    this.consentedAt,
    this.withdrawnAt,
    this.recordedAt,
  });

  factory BiometricConsentItem.fromJson(Map<String, dynamic> json) {
    return BiometricConsentItem(
      consentId: json['consentId'] as String? ?? '',
      purpose: json['purpose'] as String? ?? 'attendance_checkin',
      policyVersion: json['policyVersion'] as String? ?? '1.0',
      consentStatus: json['consentStatus'] as String? ?? 'NONE',
      consentedAt: json['consentedAt'] as String?,
      withdrawnAt: json['withdrawnAt'] as String?,
      recordedAt: json['recordedAt'] as String?,
    );
  }
}

class BiometricProfileItem {
  final String profileId;
  final String status;
  final String encryptionKeyVersion;
  final int embeddingDimension;
  final String modelVersion;
  final String? enrolledAt;
  final String? revokedAt;

  const BiometricProfileItem({
    required this.profileId,
    required this.status,
    required this.encryptionKeyVersion,
    required this.embeddingDimension,
    required this.modelVersion,
    this.enrolledAt,
    this.revokedAt,
  });

  factory BiometricProfileItem.fromJson(Map<String, dynamic> json) {
    return BiometricProfileItem(
      profileId: json['profileId'] as String? ?? '',
      status: json['status'] as String? ?? 'NONE',
      encryptionKeyVersion: json['encryptionKeyVersion'] as String? ?? '',
      embeddingDimension: (json['embeddingDimension'] as num?)?.toInt() ?? 0,
      modelVersion: json['modelVersion'] as String? ?? '',
      enrolledAt: json['enrolledAt'] as String?,
      revokedAt: json['revokedAt'] as String?,
    );
  }
}
