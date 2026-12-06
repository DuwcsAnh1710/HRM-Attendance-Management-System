import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/auth/session_provider.dart';
import '../../core/error/app_failure.dart';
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
                if (bio != null)
                  Card(
                    child: ListTile(
                      leading: const Icon(Icons.face_outlined),
                      title: const Text('Trạng thái sinh trắc học'),
                      subtitle: Text('Consent: ${bio.consentStatus} • Profile: ${bio.profileStatus}'),
                      trailing: Icon(
                        bio.faceServiceAvailable ? Icons.check_circle : Icons.info_outline,
                        color: bio.faceServiceAvailable ? Colors.green : Colors.orange,
                      ),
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
