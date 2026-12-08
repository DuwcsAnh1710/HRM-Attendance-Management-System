import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../core/auth/session_provider.dart';
import '../../core/network/app_router.dart';
import '../../core/theme/app_theme.dart';
import '../../core/utils/date_formatter.dart';
import '../../shared/widgets/app_widgets.dart';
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
    final initials = emp.fullName
        .trim()
        .split(RegExp(r'\s+'))
        .where((s) => s.isNotEmpty)
        .take(2)
        .map((s) => s[0].toUpperCase())
        .join();

    return RefreshIndicator(
      onRefresh: () async {
        await ref.read(sessionProvider.notifier).refreshBootstrap();
        ref.invalidate(_dashboardDataProvider);
      },
      child: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          Container(
            padding: const EdgeInsets.all(18),
            decoration: BoxDecoration(
              gradient: const LinearGradient(
                begin: Alignment.topLeft,
                end: Alignment.bottomRight,
                colors: [AppColors.primaryDark, AppColors.primary],
              ),
              borderRadius: BorderRadius.circular(18),
            ),
            child: Row(
              children: [
                CircleAvatar(
                  radius: 26,
                  backgroundColor: Colors.white.withValues(alpha: 0.2),
                  child: Text(
                    initials.isEmpty ? 'NV' : initials,
                    style: const TextStyle(
                      color: Colors.white,
                      fontWeight: FontWeight.w700,
                      fontSize: 16,
                    ),
                  ),
                ),
                const SizedBox(width: 14),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        emp.fullName,
                        style: const TextStyle(
                          color: Colors.white,
                          fontSize: 17,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                      const SizedBox(height: 3),
                      Text(
                        '${emp.employeeCode} • ${emp.positionName ?? 'Nhân viên'}'
                        '${emp.departmentName != null ? ' • ${emp.departmentName}' : ''}',
                        style: TextStyle(
                          color: Colors.white.withValues(alpha: 0.85),
                          fontSize: 13,
                        ),
                      ),
                    ],
                  ),
                ),
                IconButton(
                  icon: const Icon(Icons.qr_code_scanner, color: Colors.white),
                  tooltip: 'Hồ sơ & CCCD',
                  onPressed: () => context.push(AppRoutes.profile),
                ),
              ],
            ),
          ),
          const SizedBox(height: 14),
          asyncData.when(
            loading: () => const Padding(
              padding: EdgeInsets.symmetric(vertical: 40),
              child: Center(child: CircularProgressIndicator()),
            ),
            error: (err, _) => AppInfoBanner(
              message: 'Không tải được dữ liệu: $err',
              tone: AppTone.error,
              action: TextButton(
                onPressed: () => ref.invalidate(_dashboardDataProvider),
                child: const Text('Thử lại'),
              ),
            ),
            data: (data) => Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                _TodayAttendanceCard(
                  eligible: bootstrap.eligibility.attendanceEligible,
                  status: data.status,
                ),
                const SizedBox(height: 14),
                _MonthlySummaryCard(dashboard: data.dashboard),
                const SizedBox(height: 14),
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
                Container(
                  padding: const EdgeInsets.all(8),
                  decoration: BoxDecoration(
                    color: AppColors.primarySoft,
                    borderRadius: BorderRadius.circular(10),
                  ),
                  child: const Icon(
                    Icons.access_time_filled,
                    color: AppColors.primaryDark,
                    size: 20,
                  ),
                ),
                const SizedBox(width: 10),
                const Expanded(
                  child: Text(
                    'Chấm công hôm nay',
                    style: TextStyle(fontSize: 16, fontWeight: FontWeight.w700),
                  ),
                ),
                if (s != null)
                  AppStatusBadge(
                    label: switch (s.nextAction) {
                      'CHECK_IN' => 'Chờ Check-in',
                      'CHECK_OUT' => 'Đang làm việc',
                      'COMPLETED' => 'Hoàn tất ca',
                      _ => s.nextAction,
                    },
                    tone: switch (s.nextAction) {
                      'CHECK_IN' => AppTone.warning,
                      'CHECK_OUT' => AppTone.info,
                      'COMPLETED' => AppTone.success,
                      _ => AppTone.neutral,
                    },
                  ),
              ],
            ),
            const SizedBox(height: 12),
            if (!eligible)
              const AppInfoBanner(
                message: 'Tài khoản hiện không thuộc diện chấm công trên Mobile.',
                tone: AppTone.neutral,
              )
            else if (s == null || !s.hasAssignmentToday)
              const AppInfoBanner(
                message: 'Hôm nay bạn không có ca làm việc được phân.',
                tone: AppTone.neutral,
              )
            else ...[
              Text(
                '${s.shiftName ?? s.shiftCode ?? ''} • '
                '${DateFormatter.shortTime(s.shiftStart)} - ${DateFormatter.shortTime(s.shiftEnd)}',
                style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 14),
              ),
              if (s.locationName != null) ...[
                const SizedBox(height: 4),
                Row(
                  children: [
                    const Icon(Icons.place_outlined, size: 16, color: AppColors.muted),
                    const SizedBox(width: 4),
                    Expanded(
                      child: Text(
                        '${s.locationName} (bán kính ${s.allowedRadiusMeters ?? 0}m)',
                        style: const TextStyle(color: AppColors.muted, fontSize: 13),
                      ),
                    ),
                  ],
                ),
              ],
              const SizedBox(height: 12),
              Row(
                children: [
                  Expanded(
                    child: _TimeBox(
                      label: 'Giờ vào',
                      value: DateFormatter.formatIsoTimeToHm(s.firstCheckIn),
                    ),
                  ),
                  const SizedBox(width: 10),
                  Expanded(
                    child: _TimeBox(
                      label: 'Giờ ra',
                      value: DateFormatter.formatIsoTimeToHm(s.lastCheckOut),
                    ),
                  ),
                ],
              ),
              if (s.nextAction == 'CHECK_IN' || s.nextAction == 'CHECK_OUT') ...[
                const SizedBox(height: 14),
                SizedBox(
                  width: double.infinity,
                  child: FilledButton.icon(
                    onPressed: () async {
                      final type = s.nextAction == 'CHECK_IN' ? 'in' : 'out';
                      final changed = await context.push<bool>(
                        '${AppRoutes.punch}?type=$type',
                      );
                      if (changed == true && context.mounted) {
                        ProviderScope.containerOf(context).invalidate(_dashboardDataProvider);
                      }
                    },
                    icon: const Icon(Icons.location_on_outlined),
                    label: Text(
                      s.nextAction == 'CHECK_IN' ? 'Check-in ngay' : 'Check-out ngay',
                    ),
                  ),
                ),
              ],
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
        color: AppColors.background,
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: AppColors.border),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(label, style: const TextStyle(fontSize: 12, color: AppColors.muted)),
          const SizedBox(height: 2),
          Text(
            value,
            style: const TextStyle(
              fontSize: 18,
              fontWeight: FontWeight.w700,
              color: AppColors.ink,
            ),
          ),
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
            const AppSectionHeader(title: 'Thống kê tháng hiện tại'),
            const SizedBox(height: 12),
            Row(
              children: [
                Expanded(
                  child: _StatTile(
                    label: 'Ngày công',
                    value: '${dashboard.totalWorkDays}',
                    color: AppColors.primary,
                  ),
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: _StatTile(
                    label: 'Đi muộn',
                    value: '${dashboard.lateCount}',
                    color: dashboard.lateCount > 0 ? AppColors.warning : AppColors.success,
                  ),
                ),
              ],
            ),
            const SizedBox(height: 10),
            Row(
              children: [
                Expanded(
                  child: _StatTile(
                    label: 'Tổng giờ làm',
                    value: '${hours}h',
                    color: AppColors.primaryDark,
                  ),
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: _StatTile(
                    label: 'Đơn chờ duyệt',
                    value: '${dashboard.pendingLeaveRequests}',
                    color: AppColors.muted,
                  ),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

class _StatTile extends StatelessWidget {
  final String label;
  final String value;
  final Color color;

  const _StatTile({
    required this.label,
    required this.value,
    required this.color,
  });

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(vertical: 12, horizontal: 14),
      decoration: BoxDecoration(
        color: AppColors.background,
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: AppColors.border),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            value,
            style: TextStyle(fontSize: 20, fontWeight: FontWeight.w700, color: color),
          ),
          const SizedBox(height: 2),
          Text(label, style: const TextStyle(fontSize: 12, color: AppColors.muted)),
        ],
      ),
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
            const AppSectionHeader(title: 'Số ngày phép còn lại'),
            const SizedBox(height: 10),
            if (dashboard.leaveBalances.isEmpty)
              const Text(
                'Chưa có dữ liệu phép năm.',
                style: TextStyle(color: AppColors.muted),
              )
            else
              ...dashboard.leaveBalances.map(
                (b) => Padding(
                  padding: const EdgeInsets.symmetric(vertical: 6),
                  child: Row(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      Expanded(child: Text(b.typeName)),
                      AppStatusBadge(
                        label: '${b.remainingDays} / ${b.allocatedDays} ngày',
                        tone: b.remainingDays > 0 ? AppTone.info : AppTone.neutral,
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
