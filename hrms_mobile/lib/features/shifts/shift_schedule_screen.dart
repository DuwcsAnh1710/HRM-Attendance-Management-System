import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/theme/app_theme.dart';
import '../../core/utils/date_formatter.dart';
import '../../shared/widgets/app_widgets.dart';
import 'shift_models.dart';
import 'shift_repository.dart';

final _scheduleRangeProvider = StateProvider<DateTime>((ref) {
  final now = DateTime.now();
  return DateTime(now.year, now.month, now.day);
});

final _myScheduleProvider = FutureProvider.autoDispose<List<ScheduleEntry>>((ref) {
  final start = ref.watch(_scheduleRangeProvider);
  final end = start.add(const Duration(days: 13));
  return ref.watch(shiftRepositoryProvider).getMySchedule(from: start, to: end);
});

class ShiftScheduleScreen extends ConsumerWidget {
  const ShiftScheduleScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final start = ref.watch(_scheduleRangeProvider);
    final end = start.add(const Duration(days: 13));
    final scheduleAsync = ref.watch(_myScheduleProvider);

    return Column(
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 14, 16, 6),
          child: Card(
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 4),
              child: Row(
                children: [
                  IconButton(
                    icon: const Icon(Icons.chevron_left),
                    onPressed: () => ref.read(_scheduleRangeProvider.notifier).state =
                        start.subtract(const Duration(days: 14)),
                  ),
                  Expanded(
                    child: Text(
                      '${DateFormatter.formatDisplayDate(start)} → ${DateFormatter.formatDisplayDate(end)}',
                      textAlign: TextAlign.center,
                      style: const TextStyle(
                        fontWeight: FontWeight.w700,
                        color: AppColors.ink,
                      ),
                    ),
                  ),
                  IconButton(
                    icon: const Icon(Icons.chevron_right),
                    onPressed: () => ref.read(_scheduleRangeProvider.notifier).state =
                        start.add(const Duration(days: 14)),
                  ),
                ],
              ),
            ),
          ),
        ),
        Expanded(
          child: RefreshIndicator(
            onRefresh: () async => ref.invalidate(_myScheduleProvider),
            child: scheduleAsync.when(
              loading: () => const Center(child: CircularProgressIndicator()),
              error: (err, _) => Center(child: Text('Lỗi tải lịch ca: $err')),
              data: (items) {
                if (items.isEmpty) {
                  return ListView(
                    padding: const EdgeInsets.all(16),
                    children: const [
                      SizedBox(height: 40),
                      AppEmptyState(
                        icon: Icons.event_busy_outlined,
                        title: 'Không có ca làm việc trong khoảng thời gian này.',
                      ),
                    ],
                  );
                }
                return ListView.separated(
                  padding: const EdgeInsets.all(16),
                  itemCount: items.length,
                  separatorBuilder: (_, __) => const SizedBox(height: 10),
                  itemBuilder: (_, index) {
                    final item = items[index];
                    return Card(
                      child: ListTile(
                        contentPadding: const EdgeInsets.symmetric(
                          horizontal: 14,
                          vertical: 6,
                        ),
                        leading: Container(
                          padding: const EdgeInsets.all(10),
                          decoration: BoxDecoration(
                            color: AppColors.primarySoft,
                            borderRadius: BorderRadius.circular(12),
                          ),
                          child: const Icon(
                            Icons.calendar_today_outlined,
                            color: AppColors.primaryDark,
                            size: 20,
                          ),
                        ),
                        title: Text(
                          '${DateFormatter.formatIsoDate(item.workDate)} • ${item.shiftName}',
                          style: const TextStyle(fontWeight: FontWeight.w600),
                        ),
                        subtitle: Padding(
                          padding: const EdgeInsets.only(top: 4),
                          child: Text(
                            '${DateFormatter.shortTime(item.startTime)} - ${DateFormatter.shortTime(item.endTime)}'
                            '${item.isOvernight ? ' (Ca qua ngày)' : ''}',
                            style: const TextStyle(color: AppColors.muted),
                          ),
                        ),
                        trailing: AppStatusBadge(
                          label: item.shiftCode,
                          tone: item.isOvernight ? AppTone.warning : AppTone.info,
                        ),
                      ),
                    );
                  },
                );
              },
            ),
          ),
        ),
      ],
    );
  }
}
