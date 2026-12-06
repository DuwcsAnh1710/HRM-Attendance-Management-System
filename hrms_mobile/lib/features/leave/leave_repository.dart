import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/auth/session_provider.dart';
import '../../core/constants/api_endpoints.dart';
import '../../core/network/dio_client.dart';
import '../../core/utils/date_formatter.dart';
import 'leave_models.dart';

final leaveRepositoryProvider = Provider<LeaveRepository>((ref) {
  return LeaveRepository(ref.watch(dioClientProvider));
});

class LeaveRepository {
  final DioClient _client;

  LeaveRepository(this._client);

  Future<List<LeaveTypeModel>> getLeaveTypes() {
    return _client.get<List<LeaveTypeModel>>(
      ApiEndpoints.leaveTypes,
      parser: (json) => (json as List)
          .map((e) => LeaveTypeModel.fromJson(e as Map<String, dynamic>))
          .toList(),
    );
  }

  Future<List<LeaveBalanceEntry>> getBalances(int year) {
    return _client.get<List<LeaveBalanceEntry>>(
      ApiEndpoints.leaveBalances,
      queryParameters: {'year': year},
      parser: (json) {
        final map = json as Map<String, dynamic>;
        return (map['entries'] as List? ?? const [])
            .map((e) => LeaveBalanceEntry.fromJson(e as Map<String, dynamic>))
            .toList();
      },
    );
  }

  Future<List<LeaveRequestItem>> getMyRequests() {
    return _client.get<List<LeaveRequestItem>>(
      ApiEndpoints.myLeaveRequests,
      parser: (json) => (json as List)
          .map((e) => LeaveRequestItem.fromJson(e as Map<String, dynamic>))
          .toList(),
    );
  }

  Future<LeaveRequestItem> submitRequest({
    required String leaveTypeId,
    required DateTime startDate,
    required DateTime endDate,
    required String startPeriod,
    required String endPeriod,
    required String reason,
  }) {
    return _client.post<LeaveRequestItem>(
      ApiEndpoints.leaveRequests,
      data: {
        'leaveTypeId': leaveTypeId,
        'startDate': DateFormatter.formatDate(startDate),
        'endDate': DateFormatter.formatDate(endDate),
        'startPeriod': startPeriod,
        'endPeriod': endPeriod,
        'reason': reason.trim(),
      },
      parser: (json) => LeaveRequestItem.fromJson(json as Map<String, dynamic>),
    );
  }

  Future<LeaveRequestItem> cancelRequest(String requestId) {
    return _client.post<LeaveRequestItem>(
      '${ApiEndpoints.leaveRequests}/$requestId/cancel',
      parser: (json) => LeaveRequestItem.fromJson(json as Map<String, dynamic>),
    );
  }
}
