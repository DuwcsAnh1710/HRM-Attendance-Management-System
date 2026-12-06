class ScheduleEntry {
  final String workDate;
  final String shiftCode;
  final String shiftName;
  final String startTime;
  final String endTime;
  final bool isOvernight;
  final String assignmentId;

  const ScheduleEntry({
    required this.workDate,
    required this.shiftCode,
    required this.shiftName,
    required this.startTime,
    required this.endTime,
    required this.isOvernight,
    required this.assignmentId,
  });

  factory ScheduleEntry.fromJson(Map<String, dynamic> json) {
    return ScheduleEntry(
      workDate: json['workDate'] as String? ?? '',
      shiftCode: json['shiftCode'] as String? ?? '',
      shiftName: json['shiftName'] as String? ?? '',
      startTime: json['startTime'] as String? ?? '',
      endTime: json['endTime'] as String? ?? '',
      isOvernight: json['isOvernight'] as bool? ?? false,
      assignmentId: json['assignmentId'] as String? ?? '',
    );
  }
}
