import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/auth/session_provider.dart';
import '../../core/error/app_failure.dart';
import '../../core/theme/app_theme.dart';
import '../../core/utils/date_formatter.dart';
import '../../shared/widgets/app_widgets.dart';
import 'attendance_models.dart';
import 'attendance_repository.dart';

final _historyProvider = FutureProvider.autoDispose<
    ({List<AttendanceRecord> records, List<AdjustmentItem> adjustments})>((ref) async {
  final repo = ref.watch(attendanceRepositoryProvider);
  final now = DateTime.now();
  final from = DateTime(now.year, now.month, 1);
  final to = DateTime(now.year, now.month + 1, 0);
  final records = await repo.getHistory(from: from, to: to);
  final canAdjust = ref.watch(sessionProvider).bootstrap?.features.canRequestAdjustment ?? false;
  final adjustments = canAdjust ? await repo.getMyAdjustments() : <AdjustmentItem>[];
  return (records: records, adjustments: adjustments);
});

class AttendanceHistoryScreen extends ConsumerWidget {
  const AttendanceHistoryScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final canAdjust = ref.watch(sessionProvider).bootstrap?.features.canRequestAdjustment ?? false;
    final asyncData = ref.watch(_historyProvider);

    return RefreshIndicator(
      onRefresh: () async => ref.invalidate(_historyProvider),
      child: asyncData.when(
        loading: () => const Center(child: CircularProgressIndicator()),
        error: (err, _) => Center(child: Text('Lỗi tải lịch sử công: $err')),
        data: (data) => ListView(
          padding: const EdgeInsets.all(16),
          children: [
            const AppSectionHeader(title: 'Lịch sử chấm công tháng này'),
            const SizedBox(height: 10),
            if (data.records.isEmpty)
              const AppEmptyState(
                icon: Icons.history_toggle_off,
                title: 'Chưa có bản ghi chấm công trong tháng này.',
              )
            else
              ...data.records.map(
                (r) => Padding(
                  padding: const EdgeInsets.only(bottom: 10),
                  child: Card(
                    child: Padding(
                      padding: const EdgeInsets.all(14),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Row(
                            children: [
                              Expanded(
                                child: Text(
                                  DateFormatter.formatIsoDate(r.workDate),
                                  style: const TextStyle(
                                    fontWeight: FontWeight.w700,
                                    fontSize: 15,
                                  ),
                                ),
                              ),
                              AppStatusBadge.fromStatus(r.status),
                              if (canAdjust)
                                IconButton(
                                  tooltip: 'Yêu cầu điều chỉnh',
                                  icon: const Icon(Icons.edit_calendar_outlined, size: 20),
                                  onPressed: () => _showAdjustmentDialog(context, ref, r),
                                ),
                            ],
                          ),
                          const SizedBox(height: 6),
                          Text(
                            'Vào: ${DateFormatter.formatIsoTimeToHm(r.firstCheckIn)}   •   '
                            'Ra: ${DateFormatter.formatIsoTimeToHm(r.lastCheckOut)}',
                            style: const TextStyle(fontWeight: FontWeight.w500),
                          ),
                          const SizedBox(height: 4),
                          Text(
                            'Làm: ${r.totalWorkMinutes}p • Muộn: ${r.lateMinutes}p • Sớm: ${r.earlyLeaveMinutes}p',
                            style: const TextStyle(fontSize: 12.5, color: AppColors.muted),
                          ),
                        ],
                      ),
                    ),
                  ),
                ),
              ),
            if (canAdjust) ...[
              const SizedBox(height: 14),
              const AppSectionHeader(title: 'Yêu cầu điều chỉnh công của tôi'),
              const SizedBox(height: 10),
              if (data.adjustments.isEmpty)
                const AppEmptyState(
                  icon: Icons.edit_note_outlined,
                  title: 'Chưa có yêu cầu điều chỉnh công nào.',
                )
              else
                ...data.adjustments.map(
                  (a) => Padding(
                    padding: const EdgeInsets.only(bottom: 10),
                    child: Card(
                      child: ListTile(
                        title: Text(a.reason, maxLines: 2, overflow: TextOverflow.ellipsis),
                        subtitle: Text('Tạo lúc: ${DateFormatter.formatIsoDateTime(a.createdAt)}'),
                        trailing: AppStatusBadge.fromStatus(a.status),
                      ),
                    ),
                  ),
                ),
            ],
          ],
        ),
      ),
    );
  }

  Future<void> _showAdjustmentDialog(
    BuildContext context,
    WidgetRef ref,
    AttendanceRecord record,
  ) async {
    final reasonController = TextEditingController();
    final submitted = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text('Điều chỉnh công ${DateFormatter.formatIsoDate(record.workDate)}'),
        content: TextField(
          controller: reasonController,
          maxLines: 3,
          decoration: const InputDecoration(
            labelText: 'Lý do điều chỉnh',
            border: OutlineInputBorder(),
          ),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Hủy')),
          FilledButton(
            onPressed: () => Navigator.pop(ctx, true),
            child: const Text('Gửi yêu cầu'),
          ),
        ],
      ),
    );

    if (submitted != true || !context.mounted) return;
    if (reasonController.text.trim().isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Vui lòng nhập lý do điều chỉnh.')),
      );
      return;
    }

    try {
      await ref.read(attendanceRepositoryProvider).requestAdjustment(
            attendanceId: record.attendanceId,
            reason: reasonController.text,
          );
      ref.invalidate(_historyProvider);
      if (context.mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('Đã gửi yêu cầu điều chỉnh công.')),
        );
      }
    } on AppFailure catch (e) {
      if (context.mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
      }
    }
  }
}
