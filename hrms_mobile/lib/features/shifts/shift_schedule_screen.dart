import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/utils/date_formatter.dart';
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
          padding: const EdgeInsets.fromLTRB(16, 12, 16, 4),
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
                  style: const TextStyle(fontWeight: FontWeight.w600),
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
        Expanded(
          child: RefreshIndicator(
            onRefresh: () async => ref.invalidate(_myScheduleProvider),
            child: scheduleAsync.when(
              loading: () => const Center(child: CircularProgressIndicator()),
              error: (err, _) => Center(child: Text('Lỗi tải lịch ca: $err')),
              data: (items) {
                if (items.isEmpty) {
                  return ListView(
                    children: const [
                      SizedBox(height: 80),
                      Center(child: Text('Không có ca làm việc trong khoảng thời gian này.')),
                    ],
                  );
                }
                return ListView.separated(
                  padding: const EdgeInsets.all(16),
                  itemCount: items.length,
                  separatorBuilder: (_, __) => const SizedBox(height: 8),
                  itemBuilder: (_, index) {
                    final item = items[index];
                    return Card(
                      child: ListTile(
                        leading: const Icon(Icons.calendar_today_outlined, color: Colors.indigo),
                        title: Text('${DateFormatter.formatIsoDate(item.workDate)} • ${item.shiftName}'),
                        subtitle: Text(
                          '${DateFormatter.shortTime(item.startTime)} - ${DateFormatter.shortTime(item.endTime)}'
                          '${item.isOvernight ? ' (Ca qua ngày)' : ''}',
                        ),
                        trailing: Text(
                          item.shiftCode,
                          style: const TextStyle(fontWeight: FontWeight.w500),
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
