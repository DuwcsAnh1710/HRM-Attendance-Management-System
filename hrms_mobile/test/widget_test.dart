import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:hrms_mobile/core/auth/auth_repository.dart';
import 'package:hrms_mobile/core/auth/session_provider.dart';
import 'package:hrms_mobile/core/error/app_failure.dart';
import 'package:hrms_mobile/core/network/dio_client.dart';
import 'package:hrms_mobile/core/storage/secure_storage_service.dart';
import 'package:hrms_mobile/features/attendance/attendance_models.dart';
import 'package:hrms_mobile/features/biometric/biometric_models.dart';
import 'package:hrms_mobile/features/login/login_screen.dart';
import 'package:hrms_mobile/shared/models/bootstrap_models.dart';

class _FakeSecureStorage extends SecureStorageService {
  String? _token;

  @override
  Future<String?> readToken() async => _token;

  @override
  Future<void> writeToken(String token) async {
    _token = token;
  }

  @override
  Future<void> clearToken() async {
    _token = null;
  }
}

class _FakeAuthRepository extends AuthRepository {
  _FakeAuthRepository(SecureStorageService storage) : super(DioClient(storage));
}

void main() {
  test('MobileBootstrap.fromJson parses full payload', () {
    final bootstrap = MobileBootstrap.fromJson({
      'employee': {
        'employeeId': 'emp-1',
        'employeeCode': 'EMP001',
        'fullName': 'Nguyen Van A',
        'email': 'a@hrms.local',
        'status': 'ACTIVE',
        'departmentName': 'Engineering',
        'positionName': 'Developer',
        'roles': ['EMPLOYEE'],
        'permissions': ['ATTENDANCE_CHECKIN', 'LEAVE_REQUEST'],
      },
      'eligibility': {
        'attendanceEligible': true,
        'reason': 'REQUIRED',
      },
      'policy': {
        'policyId': 'pol-1',
        'policyCode': 'POL_DEFAULT',
        'policyName': 'Default Policy',
        'requireFace': false,
        'requireLiveness': false,
        'requireGps': true,
        'maxGpsAccuracyMeters': 100,
        'faceMatchThreshold': 0.8,
        'locations': [
          {
            'locationId': 'loc-1',
            'locationName': 'HQ',
            'latitude': 10.775844,
            'longitude': 106.701823,
            'allowedRadiusMeters': 200,
          }
        ],
      },
      'biometric': {
        'consentRecorded': false,
        'consentStatus': 'NONE',
        'profileId': null,
        'profileStatus': 'NONE',
        'faceServiceAvailable': false,
      },
      'features': {
        'canCheckIn': true,
        'canEnrollBiometric': true,
        'canRequestLeave': true,
        'canRequestAdjustment': true,
      },
    });

    expect(bootstrap.employee.employeeCode, 'EMP001');
    expect(bootstrap.eligibility.attendanceEligible, isTrue);
    expect(bootstrap.policy?.locations.first.allowedRadiusMeters, 200);
    expect(bootstrap.biometric.faceServiceAvailable, isFalse);
    expect(bootstrap.features.canCheckIn, isTrue);
  });

  test('AppFailure.fromDioException maps backend ErrorCode 1007', () {
    final ex = DioException(
      requestOptions: RequestOptions(path: '/auth/log-in'),
      response: Response(
        requestOptions: RequestOptions(path: '/auth/log-in'),
        statusCode: 400,
        data: {'code': 1007, 'message': 'Account is disabled'},
      ),
      type: DioExceptionType.badResponse,
    );

    final failure = AppFailure.fromDioException(ex);
    expect(failure.isAccountDisabled, isTrue);
    expect(failure.message, 'Account is disabled');
  });

  testWidgets('LoginScreen validates empty fields', (tester) async {
    final storage = _FakeSecureStorage();
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          secureStorageProvider.overrideWithValue(storage),
          sessionProvider.overrideWith(
            (ref) => SessionNotifier(storage, _FakeAuthRepository(storage)),
          ),
        ],
        child: const MaterialApp(home: LoginScreen()),
      ),
    );

    await tester.tap(find.text('Đăng nhập').last);
    await tester.pump();

    expect(find.text('Vui lòng nhập email'), findsOneWidget);
    expect(find.text('Vui lòng nhập mật khẩu'), findsOneWidget);
  });

  test('PunchResult.fromJson parses check-in response', () {
    final result = PunchResult.fromJson({
      'attemptId': 'att-1',
      'attendanceId': 'row-1',
      'punchType': 'CHECK_IN',
      'workDate': '2026-12-06',
      'gpsStatus': 'PASSED',
      'distanceFromLocationMeters': 12.5,
      'resultStatus': 'SUCCESS',
      'eventTime': '2026-12-06T01:00:00Z',
      'lateMinutes': 0,
      'earlyLeaveMinutes': 0,
    });

    expect(result.resultStatus, 'SUCCESS');
    expect(result.gpsStatus, 'PASSED');
    expect(result.distanceFromLocationMeters, 12.5);
  });

  test('Biometric models parse consent and profile responses', () {
    final consent = BiometricConsentItem.fromJson({
      'consentId': 'c-1',
      'purpose': 'attendance_checkin',
      'policyVersion': '1.0',
      'consentStatus': 'RECORDED',
      'consentedAt': '2026-12-06T01:00:00Z',
    });
    final profile = BiometricProfileItem.fromJson({
      'profileId': 'p-1',
      'status': 'ACTIVE',
      'encryptionKeyVersion': 'v1',
      'embeddingDimension': 512,
      'modelVersion': 'arcface-v1',
    });

    expect(consent.consentStatus, 'RECORDED');
    expect(profile.status, 'ACTIVE');
    expect(profile.embeddingDimension, 512);
  });
}
