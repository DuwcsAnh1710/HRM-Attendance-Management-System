import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../core/auth/session_provider.dart';
import '../../core/error/app_failure.dart';
import '../../core/network/app_router.dart';
import '../../core/theme/app_theme.dart';
import '../../shared/widgets/app_widgets.dart';
import 'profile_repository.dart';

class ProfileScreen extends ConsumerWidget {
  const ProfileScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final session = ref.watch(sessionProvider);
    final emp = session.bootstrap?.employee;
    final bio = session.bootstrap?.biometric;

    return Scaffold(
      appBar: AppBar(title: const Text('Hồ sơ & Cài đặt')),
      body: emp == null
          ? const Center(child: CircularProgressIndicator())
          : ListView(
              padding: const EdgeInsets.all(16),
              children: [
                Card(
                  child: Column(
                    children: [
                      ListTile(
                        leading: const Icon(Icons.badge_outlined),
                        title: const Text('Mã nhân viên'),
                        trailing: Text(emp.employeeCode),
                      ),
                      ListTile(
                        leading: const Icon(Icons.person_outline),
                        title: const Text('Họ và tên'),
                        trailing: Text(emp.fullName),
                      ),
                      ListTile(
                        leading: const Icon(Icons.email_outlined),
                        title: const Text('Email'),
                        trailing: Text(emp.email),
                      ),
                      ListTile(
                        leading: const Icon(Icons.apartment_outlined),
                        title: const Text('Phòng ban'),
                        trailing: Text(emp.departmentName ?? '--'),
                      ),
                      ListTile(
                        leading: const Icon(Icons.work_outline),
                        title: const Text('Chức vụ'),
                        trailing: Text(emp.positionName ?? '--'),
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 12),
                Card(
                  child: ListTile(
                    leading: Container(
                      padding: const EdgeInsets.all(8),
                      decoration: BoxDecoration(
                        color: AppColors.primarySoft,
                        borderRadius: BorderRadius.circular(10),
                      ),
                      child: const Icon(Icons.nfc, color: AppColors.primaryDark),
                    ),
                    title: const Text(
                      'Cập nhật CCCD qua NFC',
                      style: TextStyle(fontWeight: FontWeight.w600),
                    ),
                    subtitle: Text(emp.cccdNumber == null
                        ? 'Số CCCD chưa có trong hồ sơ'
                        : 'CCCD ••••${emp.cccdNumber!.length >= 4 ? emp.cccdNumber!.substring(emp.cccdNumber!.length - 4) : ''}'),
                    trailing: AppStatusBadge(
                      label: emp.identityVerified ? 'Đã xác thực' : 'Chưa xác thực',
                      tone: emp.identityVerified ? AppTone.success : AppTone.warning,
                    ),
                    onTap: () async {
                      final updated = await context.push<bool>(AppRoutes.cccdScan);
                      if (updated == true && context.mounted) {
                        ScaffoldMessenger.of(context).showSnackBar(
                          const SnackBar(content: Text('Đã cập nhật thông tin CCCD.')),
                        );
                      }
                    },
                  ),
                ),
                const SizedBox(height: 12),
                if (bio != null)
                  Card(
                    child: ListTile(
                      leading: const Icon(Icons.face_outlined),
                      title: const Text('Sinh trắc học khuôn mặt'),
                      subtitle: Text('Consent: ${bio.consentStatus} • Profile: ${bio.profileStatus}'),
                      trailing: const Icon(Icons.chevron_right),
                      onTap: () => context.push(AppRoutes.biometric),
                    ),
                  ),
                const SizedBox(height: 12),
                Card(
                  child: Column(
                    children: [
                      ListTile(
                        leading: const Icon(Icons.lock_reset_outlined),
                        title: const Text('Đổi mật khẩu'),
                        trailing: const Icon(Icons.chevron_right),
                        onTap: () => _showChangePasswordDialog(context, ref),
                      ),
                      const Divider(height: 1),
                      ListTile(
                        leading: const Icon(Icons.logout, color: Colors.red),
                        title: const Text('Đăng xuất', style: TextStyle(color: Colors.red)),
                        onTap: session.isBusy
                            ? null
                            : () => ref.read(sessionProvider.notifier).logout(),
                      ),
                    ],
                  ),
                ),
              ],
            ),
    );
  }

  Future<void> _showChangePasswordDialog(BuildContext context, WidgetRef ref) async {
    final oldCtrl = TextEditingController();
    final newCtrl = TextEditingController();

    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Đổi mật khẩu'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            TextField(
              controller: oldCtrl,
              obscureText: true,
              decoration: const InputDecoration(labelText: 'Mật khẩu hiện tại'),
            ),
            const SizedBox(height: 12),
            TextField(
              controller: newCtrl,
              obscureText: true,
              decoration: const InputDecoration(labelText: 'Mật khẩu mới (>= 8 ký tự)'),
            ),
          ],
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Hủy')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('Lưu')),
        ],
      ),
    );

    if (ok != true || !context.mounted) return;
    if (newCtrl.text.length < 8) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Mật khẩu mới phải có ít nhất 8 ký tự.')),
      );
      return;
    }

    try {
      await ref.read(profileRepositoryProvider).changePassword(
            oldPassword: oldCtrl.text,
            newPassword: newCtrl.text,
          );
      if (context.mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('Đổi mật khẩu thành công. Vui lòng đăng nhập lại.')),
        );
      }
      await ref.read(sessionProvider.notifier).forceExpire('Mật khẩu đã thay đổi. Vui lòng đăng nhập lại.');
    } on AppFailure catch (e) {
      if (context.mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
      }
    }
  }
}
