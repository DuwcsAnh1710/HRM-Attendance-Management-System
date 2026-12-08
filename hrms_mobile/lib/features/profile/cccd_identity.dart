class CccdIdentity {
  final String cccdNumber;
  final String fullName;
  final String dateOfBirth;
  final String gender;
  final String cccdExpiryDate;
  final String? nationality;
  final String? placeOfOrigin;
  final String? permanentAddress;
  final String? cccdIssueDate;
  final bool identityVerified;
  final String? identityVerifiedAt;
  final String? identityVerificationMethod;

  const CccdIdentity({
    required this.cccdNumber,
    required this.fullName,
    required this.dateOfBirth,
    required this.gender,
    required this.cccdExpiryDate,
    this.nationality,
    this.placeOfOrigin,
    this.permanentAddress,
    this.cccdIssueDate,
    this.identityVerified = false,
    this.identityVerifiedAt,
    this.identityVerificationMethod,
  });

  factory CccdIdentity.fromJson(Map<Object?, Object?> json) {
    String requiredText(String key) {
      final value = json[key];
      if (value is! String || value.isEmpty) {
        throw const FormatException('Dữ liệu CCCD không đầy đủ.');
      }
      return value;
    }

    final number = requiredText('cccdNumber');
    if (!RegExp(r'^[0-9]{12}$').hasMatch(number)) {
      throw const FormatException('Không đọc được số CCCD đầy đủ từ chip.');
    }
    return CccdIdentity(
      cccdNumber: number,
      fullName: requiredText('fullName'),
      dateOfBirth: requiredText('dateOfBirth'),
      gender: requiredText('gender'),
      cccdExpiryDate: requiredText('cccdExpiryDate'),
      nationality: json['nationality'] as String?,
      placeOfOrigin: json['placeOfOrigin'] as String?,
      permanentAddress: json['permanentAddress'] as String?,
      cccdIssueDate: json['cccdIssueDate'] as String?,
      identityVerified: json['identityVerified'] as bool? ?? false,
      identityVerifiedAt: json['identityVerifiedAt'] as String?,
      identityVerificationMethod: json['identityVerificationMethod'] as String?,
    );
  }

  Map<String, String> toRequest() => {
    'cccdNumber': cccdNumber,
    'fullName': fullName,
    'dateOfBirth': dateOfBirth,
    'gender': gender,
    'cccdExpiryDate': cccdExpiryDate,
    if (nationality != null) 'nationality': nationality!,
    if (placeOfOrigin != null) 'placeOfOrigin': placeOfOrigin!,
    if (permanentAddress != null) 'permanentAddress': permanentAddress!,
    if (cccdIssueDate != null) 'cccdIssueDate': cccdIssueDate!,
  };
}
