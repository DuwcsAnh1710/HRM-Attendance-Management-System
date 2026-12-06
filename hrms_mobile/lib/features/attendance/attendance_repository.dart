import 'dart:convert';
import 'dart:typed_data';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/auth/session_provider.dart';
import '../../core/constants/api_endpoints.dart';
import '../../core/network/dio_client.dart';
import '../../core/utils/date_formatter.dart';
import 'attendance_models.dart';

final attendanceRepositoryProvider = Provider<AttendanceRepository>((ref) {
  return AttendanceRepository(ref.watch(dioClientProvider));
});

class AttendanceRepository {
  final DioClient _client;

  AttendanceRepository(this._client);

  Future<List<AttendanceRecord>> getHistory({
    required DateTime from,
    required DateTime to,
  }) {
    return _client.get<List<AttendanceRecord>>(
      ApiEndpoints.attendanceHistory,
      queryParameters: {
        'from': DateFormatter.formatDate(from),
        'to': DateFormatter.formatDate(to),
      },
      parser: (json) => (json as List)
          .map((e) => AttendanceRecord.fromJson(e as Map<String, dynamic>))
          .toList(),
    );
  }

  Future<List<AdjustmentItem>> getMyAdjustments() {
    return _client.get<List<AdjustmentItem>>(
      ApiEndpoints.myAttendanceAdjustments,
      parser: (json) => (json as List)
          .map((e) => AdjustmentItem.fromJson(e as Map<String, dynamic>))
          .toList(),
    );
  }

  Future<AdjustmentItem> requestAdjustment({
    required String attendanceId,
    String? requestedCheckInIso,
    String? requestedCheckOutIso,
    required String reason,
  }) {
    return _client.post<AdjustmentItem>(
      ApiEndpoints.attendanceAdjustments,
      data: {
        'attendanceId': attendanceId,
        if (requestedCheckInIso != null) 'requestedCheckIn': requestedCheckInIso,
        if (requestedCheckOutIso != null) 'requestedCheckOut': requestedCheckOutIso,
        'reason': reason.trim(),
      },
      parser: (json) => AdjustmentItem.fromJson(json as Map<String, dynamic>),
    );
  }

  Future<PunchResult> punch({
    required bool isCheckIn,
    required double latitude,
    required double longitude,
    required double gpsAccuracyMeters,
    required String clientRequestId,
    Uint8List? faceImageBytes,
  }) {
    return _client.post<PunchResult>(
      isCheckIn ? ApiEndpoints.checkIn : ApiEndpoints.checkOut,
      data: {
        'latitude': latitude,
        'longitude': longitude,
        'gpsAccuracyMeters': gpsAccuracyMeters,
        'clientRequestId': clientRequestId,
        if (faceImageBytes != null) 'faceImageBase64': base64Encode(faceImageBytes),
        if (faceImageBytes != null) 'faceImageMimeType': 'image/jpeg',
      },
      parser: (json) => PunchResult.fromJson(json as Map<String, dynamic>),
    );
  }
}
