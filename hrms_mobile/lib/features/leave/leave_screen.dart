import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/auth/session_provider.dart';
import '../../core/error/app_failure.dart';
import '../../core/utils/date_formatter.dart';
import 'leave_models.dart';
import 'leave_repository.dart';

final _leaveDataProvider = FutureProvider.autoDispose<
    ({
      List<LeaveTypeModel> types,
      List<LeaveBalanceEntry> balances,
      List<LeaveRequestItem> requests,
    })>((ref) async {
  final repo = ref.watch(leaveRepositoryProvider);
  final year = DateTime.now().year;
  final results = await Future.wait([
    repo.getLeaveTypes(),
    repo.getBalances(year),
    repo.getMyRequests(),
  ]);
  return (
    types: results[0] as List<LeaveTypeModel>,
    balances: results[1] as List<LeaveBalanceEntry>,
    requests: results[2] as List<LeaveRequestItem>,
  );
});

class LeaveScreen extends ConsumerWidget {
  const LeaveScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final canRequest = ref.watch(sessionProvider).bootstrap?.features.canRequestLeave ?? false;
    final asyncData = ref.watch(_leaveDataProvider);

    return Scaffold(
      floatingActionButton: canRequest
          ? FloatingActionButton.extended(
              onPressed: () {
                final types = asyncData.valueOrNull?.types ?? const [];
                if (types.isEmpty) return;
                _showCreateLeaveSheet(context, ref, types);
              },
              icon: const Icon(Icons.add),
              label: const Text('Xin nghỉ phép'),
            )
          : null,
      body: RefreshIndicator(
        onRefresh: () async => ref.invalidate(_leaveDataProvider),
        child: asyncData.when(
          loading: () => const Center(child: CircularProgressIndicator()),
          error: (err, _) => Center(child: Text('Lỗi tải dữ liệu nghỉ phép: $err')),
          data: (data) => ListView(
            padding: const EdgeInsets.fromLTRB(16, 16, 16, 88),
            children: [
              const Text(
                'Số dư ngày phép năm nay',
                style: TextStyle(fontSize: 16, fontWeight: FontWeight.w600),
              ),
              const SizedBox(height: 8),
              if (data.balances.isEmpty)
                const Card(
                  child: Padding(
                    padding: EdgeInsets.all(16),
                    child: Text('Chưa được cấp phát số dư phép.'),
                  ),
                )
              else
                ...data.balances.map(
                  (b) => Card(
                    child: ListTile(
                      title: Text(b.typeName),
                      subtitle: Text('Đã dùng: ${b.usedDays} / Cấp: ${b.allocatedDays} ngày'),
                      trailing: Text(
                        'Còn ${b.remainingDays}',
                        style: const TextStyle(
                          fontWeight: FontWeight.bold,
                          color: Colors.indigo,
                        ),
                      ),
                    ),
                  ),
                ),
              const SizedBox(height: 20),
              const Text(
                'Đơn nghỉ phép của tôi',
                style: TextStyle(fontSize: 16, fontWeight: FontWeight.w600),
              ),
              const SizedBox(height: 8),
              if (data.requests.isEmpty)
                const Card(
                  child: Padding(
                    padding: EdgeInsets.all(16),
                    child: Text('Bạn chưa gửi đơn nghỉ phép nào.'),
                  ),
                )
              else
                ...data.requests.map(
                  (req) => Card(
                    child: Padding(
                      padding: const EdgeInsets.all(14),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Row(
                            children: [
                              Expanded(
                                child: Text(
                                  '${req.typeName} (${req.totalDays} ngày)',
                                  style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 15),
                                ),
                              ),
                              const SizedBox(width: 8),
                              Chip(
                                label: Text(req.status, style: const TextStyle(fontSize: 11)),
                                visualDensity: VisualDensity.compact,
                              ),
                            ],
                          ),
                          const SizedBox(height: 4),
                          Text(
                            '${DateFormatter.formatIsoDate(req.startDate)} → ${DateFormatter.formatIsoDate(req.endDate)}',
                          ),
                          const SizedBox(height: 4),
                          Text(
                            req.reason,
                            maxLines: 3,
                            overflow: TextOverflow.ellipsis,
                            style: TextStyle(color: Colors.grey[700]),
                          ),
                          if (canRequest && req.status == 'PENDING') ...[
                            const SizedBox(height: 6),
                            Align(
                              alignment: Alignment.centerRight,
                              child: TextButton.icon(
                                onPressed: () => _cancelRequest(context, ref, req.requestId),
                                style: TextButton.styleFrom(foregroundColor: Colors.red),
                                icon: const Icon(Icons.cancel_outlined, size: 18),
                                label: const Text('Hủy đơn'),
                              ),
                            ),
                          ],
                        ],
                      ),
                    ),
                  ),
                ),
            ],
          ),
        ),
      ),
    );
  }

  Future<void> _cancelRequest(
    BuildContext context,
    WidgetRef ref,
    String requestId,
  ) async {
    try {
      await ref.read(leaveRepositoryProvider).cancelRequest(requestId);
      ref.invalidate(_leaveDataProvider);
      if (context.mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('Đã hủy đơn nghỉ phép.')),
        );
      }
    } on AppFailure catch (e) {
      if (context.mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
      }
    }
  }

  Future<void> _showCreateLeaveSheet(
    BuildContext context,
    WidgetRef ref,
    List<LeaveTypeModel> types,
  ) async {
    String selectedTypeId = types.first.leaveTypeId;
    DateTime startDate = DateTime.now().add(const Duration(days: 1));
    DateTime endDate = startDate;
    String startPeriod = 'FULL_DAY';
    String endPeriod = 'FULL_DAY';
    final reasonController = TextEditingController();

    await showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setModalState) => Padding(
          padding: EdgeInsets.fromLTRB(
            16,
            16,
            16,
            MediaQuery.of(ctx).viewInsets.bottom + 16,
          ),
          child: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                const Text(
                  'Tạo yêu cầu nghỉ phép',
                  style: TextStyle(fontSize: 18, fontWeight: FontWeight.bold),
                ),
                const SizedBox(height: 12),
                DropdownButtonFormField<String>(
                  initialValue: selectedTypeId,
                  decoration: const InputDecoration(
                    labelText: 'Loại nghỉ phép',
                    border: OutlineInputBorder(),
                  ),
                  items: types
                      .map((t) => DropdownMenuItem(
                            value: t.leaveTypeId,
                            child: Text(t.typeName),
                          ))
                      .toList(),
                  onChanged: (v) {
                    if (v != null) setModalState(() => selectedTypeId = v);
                  },
                ),
                const SizedBox(height: 12),
                Row(
                  children: [
                    Expanded(
                      child: OutlinedButton.icon(
                        icon: const Icon(Icons.date_range),
                        label: Text('Từ: ${DateFormatter.formatDisplayDate(startDate)}'),
                        onPressed: () async {
                          final picked = await showDatePicker(
                            context: ctx,
                            initialDate: startDate,
                            firstDate: DateTime.now().subtract(const Duration(days: 30)),
                            lastDate: DateTime.now().add(const Duration(days: 365)),
                          );
                          if (picked != null) {
                            setModalState(() {
                              startDate = picked;
                              if (endDate.isBefore(startDate)) endDate = startDate;
                            });
                          }
                        },
                      ),
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      child: OutlinedButton.icon(
                        icon: const Icon(Icons.date_range),
                        label: Text('Đến: ${DateFormatter.formatDisplayDate(endDate)}'),
                        onPressed: () async {
                          final picked = await showDatePicker(
                            context: ctx,
                            initialDate: endDate,
                            firstDate: startDate,
                            lastDate: DateTime.now().add(const Duration(days: 365)),
                          );
                          if (picked != null) setModalState(() => endDate = picked);
                        },
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 12),
                DropdownButtonFormField<String>(
                  initialValue: startPeriod,
                  decoration: const InputDecoration(
                    labelText: 'Buổi nghỉ',
                    border: OutlineInputBorder(),
                  ),
                  items: const [
                    DropdownMenuItem(value: 'FULL_DAY', child: Text('Cả ngày')),
                    DropdownMenuItem(value: 'MORNING', child: Text('Buổi sáng')),
                    DropdownMenuItem(value: 'AFTERNOON', child: Text('Buổi chiều')),
                  ],
                  onChanged: (v) {
                    if (v != null) {
                      setModalState(() {
                        startPeriod = v;
                        endPeriod = v;
                      });
                    }
                  },
                ),
                const SizedBox(height: 12),
                TextField(
                  controller: reasonController,
                  maxLines: 3,
                  decoration: const InputDecoration(
                    labelText: 'Lý do nghỉ phép',
                    border: OutlineInputBorder(),
                  ),
                ),
                const SizedBox(height: 16),
                FilledButton(
                  onPressed: () async {
                    if (reasonController.text.trim().isEmpty) return;
                    try {
                      await ref.read(leaveRepositoryProvider).submitRequest(
                            leaveTypeId: selectedTypeId,
                            startDate: startDate,
                            endDate: endDate,
                            startPeriod: startPeriod,
                            endPeriod: endPeriod,
                            reason: reasonController.text,
                          );
                      ref.invalidate(_leaveDataProvider);
                      if (ctx.mounted) Navigator.pop(ctx);
                      if (context.mounted) {
                        ScaffoldMessenger.of(context).showSnackBar(
                          const SnackBar(content: Text('Đã gửi đơn nghỉ phép.')),
                        );
                      }
                    } on AppFailure catch (e) {
                      if (context.mounted) {
                        ScaffoldMessenger.of(context).showSnackBar(
                          SnackBar(content: Text(e.message)),
                        );
                      }
                    }
                  },
                  child: const Text('Gửi đơn'),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
