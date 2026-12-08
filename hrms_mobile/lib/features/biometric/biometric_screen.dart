import 'dart:typed_data';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../core/auth/session_provider.dart';
import '../../core/error/app_failure.dart';
import '../../core/network/app_router.dart';
import '../../core/theme/app_theme.dart';
import '../../core/utils/date_formatter.dart';
import '../../shared/widgets/app_widgets.dart';
import 'biometric_models.dart';
import 'biometric_repository.dart';

final _biometricDataProvider = FutureProvider.autoDispose<
    ({List<BiometricConsentItem> consents, BiometricProfileItem? profile})>((ref) async {
  final repo = ref.watch(biometricRepositoryProvider);
  final consents = await repo.getMyConsents();
  final profile = await repo.getActiveProfileOrNull();
  return (consents: consents, profile: profile);
});

class BiometricScreen extends ConsumerWidget {
  const BiometricScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final session = ref.watch(sessionProvider);
    final bioInfo = session.bootstrap?.biometric;
    final canEnroll = session.bootstrap?.features.canEnrollBiometric ?? false;
    final faceAvailable = bioInfo?.faceServiceAvailable ?? false;
    final asyncData = ref.watch(_biometricDataProvider);

    return Scaffold(
      appBar: AppBar(title: const Text('Sinh trắc học khuôn mặt')),
      body: RefreshIndicator(
        onRefresh: () async {
          await ref.read(sessionProvider.notifier).refreshBootstrap();
          ref.invalidate(_biometricDataProvider);
        },
        child: asyncData.when(
          loading: () => const Center(child: CircularProgressIndicator()),
          error: (err, _) => Center(child: Text('Lỗi tải thông tin sinh trắc học: $err')),
          data: (data) {
            final latestConsent = data.consents.isEmpty ? null : data.consents.first;
            final consentRecorded = latestConsent?.consentStatus == 'RECORDED';
            final profile = data.profile;

            return ListView(
              padding: const EdgeInsets.all(16),
              children: [
                if (!faceAvailable) ...[
                  const AppInfoBanner(
                    message:
                        'Dịch vụ nhận diện khuôn mặt (M5.2 Python Face Service) hiện chưa được kích hoạt. '
                        'Bạn vẫn có thể quản lý Consent sinh trắc học; chức năng đăng ký & xác thực khuôn mặt sẽ mở khi M5.2 sẵn sàng.',
                    tone: AppTone.warning,
                  ),
                  const SizedBox(height: 12),
                ],
                Card(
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
                                Icons.privacy_tip_outlined,
                                color: AppColors.primaryDark,
                                size: 20,
                              ),
                            ),
                            const SizedBox(width: 10),
                            const Expanded(
                              child: Text(
                                'Đồng ý xử lý dữ liệu (Consent)',
                                style: TextStyle(fontSize: 15.5, fontWeight: FontWeight.w700),
                              ),
                            ),
                            const SizedBox(width: 8),
                            AppStatusBadge.fromStatus(latestConsent?.consentStatus ?? 'NONE'),
                          ],
                        ),
                        const SizedBox(height: 10),
                        const Text(
                          'Dữ liệu khuôn mặt chỉ được dùng để xác thực 1:1 khi chấm công, '
                          'được mã hóa AES-256-GCM tại máy chủ và không lưu ảnh thô trên thiết bị.',
                          style: TextStyle(color: AppColors.muted, height: 1.4),
                        ),
                        const SizedBox(height: 14),
                        SizedBox(
                          width: double.infinity,
                          child: !consentRecorded
                              ? FilledButton(
                                  onPressed: () => _recordConsent(context, ref),
                                  child: const Text('Tôi đồng ý cung cấp dữ liệu khuôn mặt'),
                                )
                              : OutlinedButton(
                                  onPressed: () => _withdrawConsent(context, ref),
                                  style: OutlinedButton.styleFrom(
                                    foregroundColor: AppColors.error,
                                  ),
                                  child: const Text('Thu hồi đồng ý (Withdraw Consent)'),
                                ),
                        ),
                      ],
                    ),
                  ),
                ),
                const SizedBox(height: 12),
                Card(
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
                                Icons.face_retouching_natural,
                                color: AppColors.primaryDark,
                                size: 20,
                              ),
                            ),
                            const SizedBox(width: 10),
                            const Expanded(
                              child: Text(
                                'Hồ sơ khuôn mặt (Face Profile)',
                                style: TextStyle(fontSize: 15.5, fontWeight: FontWeight.w700),
                              ),
                            ),
                            const SizedBox(width: 8),
                            AppStatusBadge.fromStatus(profile?.status ?? 'NONE'),
                          ],
                        ),
                        const SizedBox(height: 10),
                        if (profile != null) ...[
                          Text('Phiên bản model: ${profile.modelVersion}'),
                          const SizedBox(height: 2),
                          Text('Key version: ${profile.encryptionKeyVersion}'),
                          const SizedBox(height: 2),
                          Text(
                            'Ngày đăng ký: ${DateFormatter.formatIsoDateTime(profile.enrolledAt)}',
                          ),
                        ] else
                          const Text(
                            'Bạn chưa có hồ sơ khuôn mặt đang hoạt động.',
                            style: TextStyle(color: AppColors.muted),
                          ),
                        const SizedBox(height: 14),
                        if (canEnroll)
                          SizedBox(
                            width: double.infinity,
                            child: FilledButton.icon(
                              onPressed: (!consentRecorded || !faceAvailable)
                                  ? null
                                  : () => _enrollFace(context, ref),
                              icon: const Icon(Icons.camera_front_outlined),
                              label: Text(
                                faceAvailable
                                    ? (profile == null ? 'Đăng ký khuôn mặt' : 'Cập nhật khuôn mặt')
                                    : 'Chờ M5.2 để đăng ký khuôn mặt',
                              ),
                            ),
                          ),
                      ],
                    ),
                  ),
                ),
              ],
            );
          },
        ),
      ),
    );
  }

  Future<void> _enrollFace(BuildContext context, WidgetRef ref) async {
    final bytes = await context.push<Uint8List>(AppRoutes.faceCapture);
    if (bytes == null || !context.mounted) return;

    showDialog<void>(
      context: context,
      barrierDismissible: false,
      builder: (_) => const Center(child: CircularProgressIndicator()),
    );
    try {
      await ref.read(biometricRepositoryProvider).enrollImage(bytes);
      await ref.read(sessionProvider.notifier).refreshBootstrap();
      ref.invalidate(_biometricDataProvider);
      if (context.mounted) {
        Navigator.of(context, rootNavigator: true).pop();
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('Đăng ký khuôn mặt thành công!')),
        );
      }
    } on AppFailure catch (e) {
      if (context.mounted) {
        Navigator.of(context, rootNavigator: true).pop();
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
      }
    } catch (_) {
      if (context.mounted) {
        Navigator.of(context, rootNavigator: true).pop();
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('Đăng ký khuôn mặt thất bại.')),
        );
      }
    }
  }

  Future<void> _recordConsent(BuildContext context, WidgetRef ref) async {
    try {
      await ref.read(biometricRepositoryProvider).recordConsent();
      await ref.read(sessionProvider.notifier).refreshBootstrap();
      ref.invalidate(_biometricDataProvider);
      if (context.mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('Đã ghi nhận đồng ý sinh trắc học.')),
        );
      }
    } on AppFailure catch (e) {
      if (context.mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
      }
    }
  }

  Future<void> _withdrawConsent(BuildContext context, WidgetRef ref) async {
    final confirm = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Thu hồi đồng ý sinh trắc học?'),
        content: const Text(
          'Hồ sơ khuôn mặt hiện tại (nếu có) sẽ bị vô hiệu hóa ngay lập tức. '
          'Nếu chính sách yêu cầu xác thực khuôn mặt, bạn sẽ không thể chấm công cho tới khi đồng ý và đăng ký lại.',
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Hủy')),
          FilledButton(
            onPressed: () => Navigator.pop(ctx, true),
            style: FilledButton.styleFrom(backgroundColor: Colors.red),
            child: const Text('Thu hồi'),
          ),
        ],
      ),
    );

    if (confirm != true || !context.mounted) return;
    try {
      await ref.read(biometricRepositoryProvider).withdrawConsent();
      await ref.read(sessionProvider.notifier).refreshBootstrap();
      ref.invalidate(_biometricDataProvider);
      if (context.mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('Đã thu hồi đồng ý sinh trắc học.')),
        );
      }
    } on AppFailure catch (e) {
      if (context.mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
      }
    }
  }
}
