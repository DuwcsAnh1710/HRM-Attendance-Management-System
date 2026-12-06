class EmployeeDashboard {
  final String today;
  final int totalWorkDays;
  final int lateCount;
  final int absentCount;
  final int totalWorkMinutes;
  final int pendingLeaveRequests;
  final List<DashboardBalanceEntry> leaveBalances;
  final List<DashboardTodayShift> todayShifts;

  const EmployeeDashboard({
    required this.today,
    required this.totalWorkDays,
    required this.lateCount,
    required this.absentCount,
    required this.totalWorkMinutes,
    required this.pendingLeaveRequests,
    required this.leaveBalances,
    required this.todayShifts,
  });

  factory EmployeeDashboard.fromJson(Map<String, dynamic> json) {
    return EmployeeDashboard(
      today: json['today'] as String? ?? '',
      totalWorkDays: (json['totalWorkDays'] as num?)?.toInt() ?? 0,
      lateCount: (json['lateCount'] as num?)?.toInt() ?? 0,
      absentCount: (json['absentCount'] as num?)?.toInt() ?? 0,
      totalWorkMinutes: (json['totalWorkMinutes'] as num?)?.toInt() ?? 0,
      pendingLeaveRequests: (json['pendingLeaveRequests'] as num?)?.toInt() ?? 0,
      leaveBalances: (json['leaveBalances'] as List? ?? const [])
          .map((e) => DashboardBalanceEntry.fromJson(e as Map<String, dynamic>))
          .toList(),
      todayShifts: (json['todayShifts'] as List? ?? const [])
          .map((e) => DashboardTodayShift.fromJson(e as Map<String, dynamic>))
          .toList(),
    );
  }
}

class DashboardBalanceEntry {
  final String typeCode;
  final String typeName;
  final double allocatedDays;
  final double remainingDays;

  const DashboardBalanceEntry({
    required this.typeCode,
    required this.typeName,
    required this.allocatedDays,
    required this.remainingDays,
  });

  factory DashboardBalanceEntry.fromJson(Map<String, dynamic> json) {
    return DashboardBalanceEntry(
      typeCode: json['typeCode'] as String? ?? '',
      typeName: json['typeName'] as String? ?? '',
      allocatedDays: (json['allocatedDays'] as num?)?.toDouble() ?? 0,
      remainingDays: (json['remainingDays'] as num?)?.toDouble() ?? 0,
    );
  }
}

class DashboardTodayShift {
  final String shiftCode;
  final String shiftName;
  final String startTime;
  final String endTime;
  final bool isOvernight;

  const DashboardTodayShift({
    required this.shiftCode,
    required this.shiftName,
    required this.startTime,
    required this.endTime,
    required this.isOvernight,
  });

  factory DashboardTodayShift.fromJson(Map<String, dynamic> json) {
    return DashboardTodayShift(
      shiftCode: json['shiftCode'] as String? ?? '',
      shiftName: json['shiftName'] as String? ?? '',
      startTime: json['startTime'] as String? ?? '',
      endTime: json['endTime'] as String? ?? '',
      isOvernight: json['isOvernight'] as bool? ?? false,
    );
  }
}

class TodayAttendanceStatus {
  final String workDate;
  final String? shiftId;
  final String? shiftCode;
  final String? shiftName;
  final String? shiftStart;
  final String? shiftEnd;
  final bool isOvernight;
  final bool hasAssignmentToday;
  final String? attendanceId;
  final String? attendanceStatus;
  final String? firstCheckIn;
  final String? lastCheckOut;
  final String nextAction;
  final String? locationName;
  final int? allowedRadiusMeters;

  const TodayAttendanceStatus({
    required this.workDate,
    this.shiftId,
    this.shiftCode,
    this.shiftName,
    this.shiftStart,
    this.shiftEnd,
    required this.isOvernight,
    required this.hasAssignmentToday,
    this.attendanceId,
    this.attendanceStatus,
    this.firstCheckIn,
    this.lastCheckOut,
    required this.nextAction,
    this.locationName,
    this.allowedRadiusMeters,
  });

  factory TodayAttendanceStatus.fromJson(Map<String, dynamic> json) {
    return TodayAttendanceStatus(
      workDate: json['workDate'] as String? ?? '',
      shiftId: json['shiftId'] as String?,
      shiftCode: json['shiftCode'] as String?,
      shiftName: json['shiftName'] as String?,
      shiftStart: json['shiftStart'] as String?,
      shiftEnd: json['shiftEnd'] as String?,
      isOvernight: json['isOvernight'] as bool? ?? false,
      hasAssignmentToday: json['hasAssignmentToday'] as bool? ?? false,
      attendanceId: json['attendanceId'] as String?,
      attendanceStatus: json['attendanceStatus'] as String?,
      firstCheckIn: json['firstCheckIn'] as String?,
      lastCheckOut: json['lastCheckOut'] as String?,
      nextAction: json['nextAction'] as String? ?? 'NONE',
      locationName: json['locationName'] as String?,
      allowedRadiusMeters: (json['allowedRadiusMeters'] as num?)?.toInt(),
    );
  }
}
