/// Models for `GET /api/mobile/bootstrap`.
class MobileBootstrap {
  final EmployeeInfo employee;
  final EligibilityInfo eligibility;
  final PolicyInfo? policy;
  final BiometricInfo biometric;
  final FeatureFlags features;

  const MobileBootstrap({
    required this.employee,
    required this.eligibility,
    required this.policy,
    required this.biometric,
    required this.features,
  });

  factory MobileBootstrap.fromJson(Map<String, dynamic> json) {
    return MobileBootstrap(
      employee: EmployeeInfo.fromJson(json['employee'] as Map<String, dynamic>),
      eligibility: EligibilityInfo.fromJson(json['eligibility'] as Map<String, dynamic>),
      policy: json['policy'] == null
          ? null
          : PolicyInfo.fromJson(json['policy'] as Map<String, dynamic>),
      biometric: BiometricInfo.fromJson(json['biometric'] as Map<String, dynamic>),
      features: FeatureFlags.fromJson(json['features'] as Map<String, dynamic>),
    );
  }
}

class EmployeeInfo {
  final String employeeId;
  final String employeeCode;
  final String fullName;
  final String email;
  final String? phone;
  final String? cccdNumber;
  final String? nationality;
  final String? placeOfOrigin;
  final String? permanentAddress;
  final String? cccdIssueDate;
  final String? cccdExpiryDate;
  final bool identityVerified;
  final String? identityVerifiedAt;
  final String? identityVerificationMethod;
  final String? avatarUrl;
  final String status;
  final String? departmentName;
  final String? positionName;
  final List<String> roles;
  final List<String> permissions;

  const EmployeeInfo({
    required this.employeeId,
    required this.employeeCode,
    required this.fullName,
    required this.email,
    this.phone,
    this.cccdNumber,
    this.nationality,
    this.placeOfOrigin,
    this.permanentAddress,
    this.cccdIssueDate,
    this.cccdExpiryDate,
    this.identityVerified = false,
    this.identityVerifiedAt,
    this.identityVerificationMethod,
    this.avatarUrl,
    required this.status,
    this.departmentName,
    this.positionName,
    required this.roles,
    required this.permissions,
  });

  factory EmployeeInfo.fromJson(Map<String, dynamic> json) {
    return EmployeeInfo(
      employeeId: json['employeeId'] as String,
      employeeCode: json['employeeCode'] as String,
      fullName: json['fullName'] as String,
      email: json['email'] as String,
      phone: json['phone'] as String?,
      cccdNumber: json['cccdNumber'] as String?,
      nationality: json['nationality'] as String?,
      placeOfOrigin: json['placeOfOrigin'] as String?,
      permanentAddress: json['permanentAddress'] as String?,
      cccdIssueDate: json['cccdIssueDate'] as String?,
      cccdExpiryDate: json['cccdExpiryDate'] as String?,
      identityVerified: json['identityVerified'] as bool? ?? false,
      identityVerifiedAt: json['identityVerifiedAt'] as String?,
      identityVerificationMethod: json['identityVerificationMethod'] as String?,
      avatarUrl: json['avatarUrl'] as String?,
      status: json['status'] as String,
      departmentName: json['departmentName'] as String?,
      positionName: json['positionName'] as String?,
      roles: List<String>.from(json['roles'] as List? ?? const []),
      permissions: List<String>.from(json['permissions'] as List? ?? const []),
    );
  }
}

class EligibilityInfo {
  final bool attendanceEligible;
  final String reason;

  const EligibilityInfo({
    required this.attendanceEligible,
    required this.reason,
  });

  factory EligibilityInfo.fromJson(Map<String, dynamic> json) {
    return EligibilityInfo(
      attendanceEligible: json['attendanceEligible'] as bool? ?? false,
      reason: json['reason'] as String? ?? 'UNKNOWN',
    );
  }
}

class PolicyInfo {
  final String policyId;
  final String policyCode;
  final String policyName;
  final bool requireFace;
  final bool requireLiveness;
  final bool requireGps;
  final int maxGpsAccuracyMeters;
  final double faceMatchThreshold;
  final List<LocationInfo> locations;

  const PolicyInfo({
    required this.policyId,
    required this.policyCode,
    required this.policyName,
    required this.requireFace,
    required this.requireLiveness,
    required this.requireGps,
    required this.maxGpsAccuracyMeters,
    required this.faceMatchThreshold,
    required this.locations,
  });

  factory PolicyInfo.fromJson(Map<String, dynamic> json) {
    return PolicyInfo(
      policyId: json['policyId'] as String,
      policyCode: json['policyCode'] as String,
      policyName: json['policyName'] as String,
      requireFace: json['requireFace'] as bool? ?? false,
      requireLiveness: json['requireLiveness'] as bool? ?? false,
      requireGps: json['requireGps'] as bool? ?? true,
      maxGpsAccuracyMeters: (json['maxGpsAccuracyMeters'] as num?)?.toInt() ?? 100,
      faceMatchThreshold: (json['faceMatchThreshold'] as num?)?.toDouble() ?? 0.80,
      locations: (json['locations'] as List? ?? const [])
          .map((e) => LocationInfo.fromJson(e as Map<String, dynamic>))
          .toList(),
    );
  }
}

class LocationInfo {
  final String locationId;
  final String locationName;
  final double latitude;
  final double longitude;
  final int allowedRadiusMeters;

  const LocationInfo({
    required this.locationId,
    required this.locationName,
    required this.latitude,
    required this.longitude,
    required this.allowedRadiusMeters,
  });

  factory LocationInfo.fromJson(Map<String, dynamic> json) {
    return LocationInfo(
      locationId: json['locationId'] as String,
      locationName: json['locationName'] as String,
      latitude: (json['latitude'] as num).toDouble(),
      longitude: (json['longitude'] as num).toDouble(),
      allowedRadiusMeters: (json['allowedRadiusMeters'] as num).toInt(),
    );
  }
}

class BiometricInfo {
  final bool consentRecorded;
  final String consentStatus;
  final String? profileId;
  final String profileStatus;
  final bool faceServiceAvailable;

  const BiometricInfo({
    required this.consentRecorded,
    required this.consentStatus,
    this.profileId,
    required this.profileStatus,
    required this.faceServiceAvailable,
  });

  factory BiometricInfo.fromJson(Map<String, dynamic> json) {
    return BiometricInfo(
      consentRecorded: json['consentRecorded'] as bool? ?? false,
      consentStatus: json['consentStatus'] as String? ?? 'NONE',
      profileId: json['profileId'] as String?,
      profileStatus: json['profileStatus'] as String? ?? 'NONE',
      faceServiceAvailable: json['faceServiceAvailable'] as bool? ?? false,
    );
  }
}

class FeatureFlags {
  final bool canCheckIn;
  final bool canEnrollBiometric;
  final bool canRequestLeave;
  final bool canRequestAdjustment;

  const FeatureFlags({
    required this.canCheckIn,
    required this.canEnrollBiometric,
    required this.canRequestLeave,
    required this.canRequestAdjustment,
  });

  factory FeatureFlags.fromJson(Map<String, dynamic> json) {
    return FeatureFlags(
      canCheckIn: json['canCheckIn'] as bool? ?? false,
      canEnrollBiometric: json['canEnrollBiometric'] as bool? ?? false,
      canRequestLeave: json['canRequestLeave'] as bool? ?? false,
      canRequestAdjustment: json['canRequestAdjustment'] as bool? ?? false,
    );
  }
}
