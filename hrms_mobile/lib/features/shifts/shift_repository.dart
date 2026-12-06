import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/auth/session_provider.dart';
import '../../core/constants/api_endpoints.dart';
import '../../core/network/dio_client.dart';
import '../../core/utils/date_formatter.dart';
import 'shift_models.dart';

final shiftRepositoryProvider = Provider<ShiftRepository>((ref) {
  return ShiftRepository(ref.watch(dioClientProvider));
});

class ShiftRepository {
  final DioClient _client;

  ShiftRepository(this._client);

  Future<List<ScheduleEntry>> getMySchedule({
    required DateTime from,
    required DateTime to,
  }) {
    return _client.get<List<ScheduleEntry>>(
      ApiEndpoints.mySchedule,
      queryParameters: {
        'from': DateFormatter.formatDate(from),
        'to': DateFormatter.formatDate(to),
      },
      parser: (json) => (json as List)
          .map((e) => ScheduleEntry.fromJson(e as Map<String, dynamic>))
          .toList(),
    );
  }
}
