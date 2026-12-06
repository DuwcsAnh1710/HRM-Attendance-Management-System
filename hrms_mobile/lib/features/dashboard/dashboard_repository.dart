import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/auth/session_provider.dart';
import '../../core/constants/api_endpoints.dart';
import '../../core/network/dio_client.dart';
import 'dashboard_models.dart';

final dashboardRepositoryProvider = Provider<DashboardRepository>((ref) {
  return DashboardRepository(ref.watch(dioClientProvider));
});

class DashboardRepository {
  final DioClient _client;

  DashboardRepository(this._client);

  Future<EmployeeDashboard> getMyDashboard() {
    return _client.get<EmployeeDashboard>(
      ApiEndpoints.myDashboard,
      parser: (json) => EmployeeDashboard.fromJson(json as Map<String, dynamic>),
    );
  }

  Future<TodayAttendanceStatus> getTodayAttendanceStatus() {
    return _client.get<TodayAttendanceStatus>(
      ApiEndpoints.attendanceStatus,
      parser: (json) => TodayAttendanceStatus.fromJson(json as Map<String, dynamic>),
    );
  }
}
