/// Backend API paths relative to `AppConfig.apiBaseUrl` (`/api`).
class ApiEndpoints {
  ApiEndpoints._();

  // Auth (M1)
  static const String login = '/auth/log-in';
  static const String refresh = '/auth/refresh';
  static const String logout = '/auth/logout';
  static const String me = '/auth/me';
  static const String changePassword = '/auth/change-password';
  static const String nfcIdentity = '/me/identity/nfc';

  // Mobile Bootstrap (Phase 1)
  static const String mobileBootstrap = '/mobile/bootstrap';

  // Attendance & Schedule (M3, M4)
  static const String attendanceStatus = '/attendance/status';
  static const String checkIn = '/attendance/check-in';
  static const String checkOut = '/attendance/check-out';
  static const String attendanceHistory = '/attendance/history';
  static const String attendanceAttempts = '/attendance/attempts';
  static const String mySchedule = '/me/schedule';
  static const String attendanceAdjustments = '/attendance-adjustments';
  static const String myAttendanceAdjustments = '/attendance-adjustments/my';

  // Biometric (M5.1 & M5.2)
  static const String biometricConsent = '/biometric/consent';
  static const String biometricProfile = '/biometric/profile';
  static const String biometricEnroll = '/biometric/enroll';
  static const String biometricEnrollImage = '/biometric/enroll-image';

  // Leave (M6)
  static const String leaveTypes = '/leave-types';
  static const String leaveBalances = '/leave-balances';
  static const String leaveRequests = '/leave-requests';
  static const String myLeaveRequests = '/leave-requests/my';

  // Dashboard (M7)
  static const String myDashboard = '/dashboards/me';
}
