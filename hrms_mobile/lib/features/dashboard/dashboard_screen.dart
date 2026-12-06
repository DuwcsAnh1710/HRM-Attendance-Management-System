import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../core/auth/session_provider.dart';
import '../../core/network/app_router.dart';
import '../../core/utils/date_formatter.dart';
import 'dashboard_models.dart';
import 'dashboard_repository.dart';

final _dashboardDataProvider = FutureProvider.autoDispose<
    ({EmployeeDashboard dashboard, TodayAttendanceStatus? status})>((ref) async {
  final repo = ref.watch(dashboardRepositoryProvider);
  final session = ref.watch(sessionProvider);
  final dashboard = await repo.getMyDashboard();
  TodayAttendanceStatus? status;
  if (session.bootstrap?.features.canCheckIn ?? false) {
    status = await repo.getTodayAttendanceStatus();
  }
  return (dashboard: dashboard, status: status);
});

class DashboardScreen extends ConsumerWidget {
  const DashboardScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final session = ref.watch(sessionProvider);
    final bootstrap = session.bootstrap;
    final asyncData = ref.watch(_dashboardDataProvider);

    if (bootstrap == null) {
      return const Center(child: CircularProgressIndicator());
    }

    final emp = bootstrap.employee;

    return RefreshIndicator(
      onRefresh: () async {
        await ref.read(sessionProvider.notifier).refreshBootstrap();
        ref.invalidate(_dashboardDataProvider);
      },
      child: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          Card(
            child: ListTile(
              leading: const CircleAvatar(child: Icon(Icons.person_outline)),
              title: Text(emp.fullName, style: const TextStyle(fontWeight: FontWeight.w600)),
              subtitle: Text(
                '${emp.employeeCode} • ${emp.positionName ?? 'Nhân viên'}'
                '${emp.departmentName != null ? ' (${emp.departmentName})' : ''}',
              ),
              trailing: IconButton(
                icon: const Icon(Icons.settings_outlined),
                tooltip: 'Hồ sơ & Cài đặt',
                onPressed: () => context.push(AppRoutes.profile),
              ),
            ),
          ),
          const SizedBox(height: 12),
          asyncData.when(
            loading: () => const Padding(
              padding: EdgeInsets.symmetric(vertical: 32),
              child: Center(child: CircularProgressIndicator()),
            ),
            error: (err, _) => Card(
              child: Padding(
                padding: const EdgeInsets.all(16),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text('Không tải được dữ liệu: $err'),
                    const SizedBox(height: 8),
                    TextButton(
                      onPressed: () => ref.invalidate(_dashboardDataProvider),
                      child: const Text('Thử lại'),
                    ),
                  ],
                ),
              ),
            ),
            data: (data) => Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                _TodayAttendanceCard(
                  eligible: bootstrap.eligibility.attendanceEligible,
                  status: data.status,
                ),
                const SizedBox(height: 12),
                _MonthlySummaryCard(dashboard: data.dashboard),
                const SizedBox(height: 12),
                _LeaveSummaryCard(dashboard: data.dashboard),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _TodayAttendanceCard extends StatelessWidget {
  final bool eligible;
  final TodayAttendanceStatus? status;

  const _TodayAttendanceCard({
    required this.eligible,
    required this.status,
  });

  @override
  Widget build(BuildContext context) {
    final s = status;
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                const Icon(Icons.access_time, color: Colors.indigo),
                const SizedBox(width: 8),
                const Expanded(
                  child: Text(
                    'Chấm công hôm nay',
                    style: TextStyle(fontSize: 16, fontWeight: FontWeight.w600),
                  ),
                ),
                if (s != null)
                  Chip(
                    label: Text(s.nextAction),
                    visualDensity: VisualDensity.compact,
                  ),
              ],
            ),
            const SizedBox(height: 10),
            if (!eligible)
              const Text('Tài khoản hiện không thuộc diện chấm công trên Mobile.')
            else if (s == null || !s.hasAssignmentToday)
              const Text('Hôm nay bạn không có ca làm việc được phân.')
            else ...[
              Text(
                'Ca: ${s.shiftName ?? s.shiftCode ?? ''} '
                '(${DateFormatter.shortTime(s.shiftStart)} - ${DateFormatter.shortTime(s.shiftEnd)})',
                style: const TextStyle(fontWeight: FontWeight.w500),
              ),
              if (s.locationName != null) ...[
                const SizedBox(height: 4),
                Text('Địa điểm: ${s.locationName} (bán kính ${s.allowedRadiusMeters ?? 0}m)'),
              ],
              const SizedBox(height: 10),
              Row(
                children: [
                  Expanded(
                    child: _TimeBox(
                      label: 'Check-in',
                      value: DateFormatter.formatIsoTimeToHm(s.firstCheckIn),
                    ),
                  ),
                  const SizedBox(width: 12),
                  Expanded(
                    child: _TimeBox(
                      label: 'Check-out',
                      value: DateFormatter.formatIsoTimeToHm(s.lastCheckOut),
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 12),
              if (s.nextAction == 'CHECK_IN' || s.nextAction == 'CHECK_OUT')
                FilledButton.icon(
                  onPressed: () async {
                    final type = s.nextAction == 'CHECK_IN' ? 'in' : 'out';
                    final changed = await context.push<bool>('${AppRoutes.punch}?type=$type');
                    if (changed == true && context.mounted) {
                      ProviderScope.containerOf(context).invalidate(_dashboardDataProvider);
                    }
                  },
                  icon: const Icon(Icons.location_on_outlined),
                  label: Text(s.nextAction == 'CHECK_IN' ? 'Check-in ngay' : 'Check-out ngay'),
                ),
            ],
          ],
        ),
      ),
    );
  }
}

class _TimeBox extends StatelessWidget {
  final String label;
  final String value;

  const _TimeBox({required this.label, required this.value});

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(vertical: 10, horizontal: 12),
      decoration: BoxDecoration(
        color: Colors.grey.shade100,
        borderRadius: BorderRadius.circular(8),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(label, style: TextStyle(fontSize: 12, color: Colors.grey[700])),
          const SizedBox(height: 2),
          Text(value, style: const TextStyle(fontSize: 18, fontWeight: FontWeight.bold)),
        ],
      ),
    );
  }
}

class _MonthlySummaryCard extends StatelessWidget {
  final EmployeeDashboard dashboard;

  const _MonthlySummaryCard({required this.dashboard});

  @override
  Widget build(BuildContext context) {
    final hours = (dashboard.totalWorkMinutes / 60).toStringAsFixed(1);
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Text(
              'Thống kê tháng hiện tại',
              style: TextStyle(fontSize: 16, fontWeight: FontWeight.w600),
            ),
            const SizedBox(height: 12),
            Row(
              mainAxisAlignment: MainAxisAlignment.spaceAround,
              children: [
                _StatItem(label: 'Ngày công', value: '${dashboard.totalWorkDays}'),
                _StatItem(label: 'Đi muộn', value: '${dashboard.lateCount}'),
                _StatItem(label: 'Giờ làm', value: '${hours}h'),
                _StatItem(label: 'Đơn chờ', value: '${dashboard.pendingLeaveRequests}'),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

class _StatItem extends StatelessWidget {
  final String label;
  final String value;

  const _StatItem({required this.label, required this.value});

  @override
  Widget build(BuildContext context) {
    return Column(
      children: [
        Text(value, style: const TextStyle(fontSize: 20, fontWeight: FontWeight.bold, color: Colors.indigo)),
        const SizedBox(height: 4),
        Text(label, style: TextStyle(fontSize: 12, color: Colors.grey[700])),
      ],
    );
  }
}

class _LeaveSummaryCard extends StatelessWidget {
  final EmployeeDashboard dashboard;

  const _LeaveSummaryCard({required this.dashboard});

  @override
  Widget build(BuildContext context) {
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Text(
              'Số ngày phép còn lại',
              style: TextStyle(fontSize: 16, fontWeight: FontWeight.w600),
            ),
            const SizedBox(height: 8),
            if (dashboard.leaveBalances.isEmpty)
              const Text('Chưa có dữ liệu phép năm.')
            else
              ...dashboard.leaveBalances.map(
                (b) => Padding(
                  padding: const EdgeInsets.symmetric(vertical: 4),
                  child: Row(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      Expanded(child: Text(b.typeName)),
                      Text(
                        '${b.remainingDays} / ${b.allocatedDays} ngày',
                        style: const TextStyle(fontWeight: FontWeight.w600),
                      ),
                    ],
                  ),
                ),
              ),
          ],
        ),
      ),
    );
  }
}
