class LeaveTypeModel {
  final String leaveTypeId;
  final String typeCode;
  final String typeName;
  final bool isPaid;

  const LeaveTypeModel({
    required this.leaveTypeId,
    required this.typeCode,
    required this.typeName,
    required this.isPaid,
  });

  factory LeaveTypeModel.fromJson(Map<String, dynamic> json) {
    return LeaveTypeModel(
      leaveTypeId: json['leaveTypeId'] as String,
      typeCode: json['typeCode'] as String? ?? '',
      typeName: json['typeName'] as String? ?? '',
      isPaid: json['isPaid'] as bool? ?? true,
    );
  }
}

class LeaveBalanceEntry {
  final String leaveTypeId;
  final String typeCode;
  final String typeName;
  final double allocatedDays;
  final double usedDays;
  final double remainingDays;

  const LeaveBalanceEntry({
    required this.leaveTypeId,
    required this.typeCode,
    required this.typeName,
    required this.allocatedDays,
    required this.usedDays,
    required this.remainingDays,
  });

  factory LeaveBalanceEntry.fromJson(Map<String, dynamic> json) {
    return LeaveBalanceEntry(
      leaveTypeId: json['leaveTypeId'] as String,
      typeCode: json['typeCode'] as String? ?? '',
      typeName: json['typeName'] as String? ?? '',
      allocatedDays: (json['allocatedDays'] as num?)?.toDouble() ?? 0,
      usedDays: (json['usedDays'] as num?)?.toDouble() ?? 0,
      remainingDays: (json['remainingDays'] as num?)?.toDouble() ?? 0,
    );
  }
}

class LeaveRequestItem {
  final String requestId;
  final String leaveTypeId;
  final String typeCode;
  final String typeName;
  final String startDate;
  final String endDate;
  final String startPeriod;
  final String endPeriod;
  final double totalDays;
  final String reason;
  final String status;
  final String createdAt;

  const LeaveRequestItem({
    required this.requestId,
    required this.leaveTypeId,
    required this.typeCode,
    required this.typeName,
    required this.startDate,
    required this.endDate,
    required this.startPeriod,
    required this.endPeriod,
    required this.totalDays,
    required this.reason,
    required this.status,
    required this.createdAt,
  });

  factory LeaveRequestItem.fromJson(Map<String, dynamic> json) {
    return LeaveRequestItem(
      requestId: json['requestId'] as String,
      leaveTypeId: json['leaveTypeId'] as String,
      typeCode: json['typeCode'] as String? ?? '',
      typeName: json['typeName'] as String? ?? '',
      startDate: json['startDate'] as String? ?? '',
      endDate: json['endDate'] as String? ?? '',
      startPeriod: json['startPeriod'] as String? ?? 'FULL_DAY',
      endPeriod: json['endPeriod'] as String? ?? 'FULL_DAY',
      totalDays: (json['totalDays'] as num?)?.toDouble() ?? 0,
      reason: json['reason'] as String? ?? '',
      status: json['status'] as String? ?? '',
      createdAt: json['createdAt'] as String? ?? '',
    );
  }
}
