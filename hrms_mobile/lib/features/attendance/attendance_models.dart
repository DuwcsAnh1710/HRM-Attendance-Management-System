class AttendanceRecord {
  final String attendanceId;
  final String workDate;
  final String? firstCheckIn;
  final String? lastCheckOut;
  final int totalWorkMinutes;
  final int lateMinutes;
  final int earlyLeaveMinutes;
  final String status;
  final String? note;

  const AttendanceRecord({
    required this.attendanceId,
    required this.workDate,
    this.firstCheckIn,
    this.lastCheckOut,
    required this.totalWorkMinutes,
    required this.lateMinutes,
    required this.earlyLeaveMinutes,
    required this.status,
    this.note,
  });

  factory AttendanceRecord.fromJson(Map<String, dynamic> json) {
    return AttendanceRecord(
      attendanceId: json['attendanceId'] as String,
      workDate: json['workDate'] as String? ?? '',
      firstCheckIn: json['firstCheckIn'] as String?,
      lastCheckOut: json['lastCheckOut'] as String?,
      totalWorkMinutes: (json['totalWorkMinutes'] as num?)?.toInt() ?? 0,
      lateMinutes: (json['lateMinutes'] as num?)?.toInt() ?? 0,
      earlyLeaveMinutes: (json['earlyLeaveMinutes'] as num?)?.toInt() ?? 0,
      status: json['status'] as String? ?? '',
      note: json['note'] as String?,
    );
  }
}

class AdjustmentItem {
  final String adjustmentId;
  final String attendanceId;
  final String? requestedCheckIn;
  final String? requestedCheckOut;
  final String reason;
  final String status;
  final String createdAt;

  const AdjustmentItem({
    required this.adjustmentId,
    required this.attendanceId,
    this.requestedCheckIn,
    this.requestedCheckOut,
    required this.reason,
    required this.status,
    required this.createdAt,
  });

  factory AdjustmentItem.fromJson(Map<String, dynamic> json) {
    return AdjustmentItem(
      adjustmentId: json['adjustmentId'] as String,
      attendanceId: json['attendanceId'] as String,
      requestedCheckIn: json['requestedCheckIn'] as String?,
      requestedCheckOut: json['requestedCheckOut'] as String?,
      reason: json['reason'] as String? ?? '',
      status: json['status'] as String? ?? '',
      createdAt: json['createdAt'] as String? ?? '',
    );
  }
}

class PunchResult {
  final String attemptId;
  final String? attendanceId;
  final String punchType;
  final String? workDate;
  final String? gpsStatus;
  final double? distanceFromLocationMeters;
  final String resultStatus;
  final String? failureReason;
  final String? eventTime;
  final String? firstCheckIn;
  final String? lastCheckOut;
  final int? lateMinutes;
  final int? earlyLeaveMinutes;

  const PunchResult({
    required this.attemptId,
    this.attendanceId,
    required this.punchType,
    this.workDate,
    this.gpsStatus,
    this.distanceFromLocationMeters,
    required this.resultStatus,
    this.failureReason,
    this.eventTime,
    this.firstCheckIn,
    this.lastCheckOut,
    this.lateMinutes,
    this.earlyLeaveMinutes,
  });

  factory PunchResult.fromJson(Map<String, dynamic> json) {
    return PunchResult(
      attemptId: json['attemptId'] as String? ?? '',
      attendanceId: json['attendanceId'] as String?,
      punchType: json['punchType'] as String? ?? '',
      workDate: json['workDate'] as String?,
      gpsStatus: json['gpsStatus'] as String?,
      distanceFromLocationMeters:
          (json['distanceFromLocationMeters'] as num?)?.toDouble(),
      resultStatus: json['resultStatus'] as String? ?? '',
      failureReason: json['failureReason'] as String?,
      eventTime: json['eventTime'] as String?,
      firstCheckIn: json['firstCheckIn'] as String?,
      lastCheckOut: json['lastCheckOut'] as String?,
      lateMinutes: (json['lateMinutes'] as num?)?.toInt(),
      earlyLeaveMinutes: (json['earlyLeaveMinutes'] as num?)?.toInt(),
    );
  }
}
