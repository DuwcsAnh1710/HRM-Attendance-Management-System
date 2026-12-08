import 'dart:typed_data';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:uuid/uuid.dart';

import '../../core/auth/session_provider.dart';
import '../../core/error/app_failure.dart';
import '../../core/location/location_service.dart';
import '../../core/network/app_router.dart';
import '../../core/permissions/permission_service.dart';
import '../../core/theme/app_theme.dart';
import '../../core/utils/date_formatter.dart';
import '../../shared/widgets/app_widgets.dart';
import 'attendance_models.dart';
import 'attendance_repository.dart';

class AttendancePunchScreen extends ConsumerStatefulWidget {
  final bool isCheckIn;

  const AttendancePunchScreen({super.key, required this.isCheckIn});

  @override
  ConsumerState<AttendancePunchScreen> createState() => _AttendancePunchScreenState();
}

class _AttendancePunchScreenState extends ConsumerState<AttendancePunchScreen> {
  static const _uuid = Uuid();

  bool _isSubmitting = false;
  GpsFix? _lastFix;
  String? _pendingClientRequestId;
  PunchResult? _result;
  String? _errorMessage;
  bool _showOpenAppSettings = false;
  bool _showOpenLocationSettings = false;

  Future<void> _performPunch() async {
    setState(() {
      _isSubmitting = true;
      _errorMessage = null;
      _showOpenAppSettings = false;
      _showOpenLocationSettings = false;
    });

    try {
      final policy = ref.read(sessionProvider).bootstrap?.policy;
      Uint8List? faceBytes;
      if (policy?.requireFace ?? false) {
        faceBytes = await context.push<Uint8List>(AppRoutes.faceCapture);
        if (faceBytes == null) {
          if (mounted) setState(() => _isSubmitting = false);
          return;
        }
      }

      final perm = await ref.read(permissionServiceProvider).requestLocation();
      if (perm != AppPermissionResult.granted) {
        setState(() {
          _errorMessage = perm == AppPermissionResult.permanentlyDenied
              ? 'Quyền vị trí đã bị từ chối vĩnh viễn. Vui lòng mở Cài đặt để cấp quyền.'
              : 'Cần cấp quyền truy cập vị trí để chấm công.';
          _showOpenAppSettings = perm == AppPermissionResult.permanentlyDenied;
          _isSubmitting = false;
        });
        return;
      }

      final fix = await ref.read(locationServiceProvider).getCurrentFix();
      _pendingClientRequestId ??= _uuid.v4();
      setState(() => _lastFix = fix);

      final result = await ref.read(attendanceRepositoryProvider).punch(
            isCheckIn: widget.isCheckIn,
            latitude: fix.latitude,
            longitude: fix.longitude,
            gpsAccuracyMeters: fix.accuracyMeters,
            clientRequestId: _pendingClientRequestId!,
            faceImageBytes: faceBytes,
          );

      setState(() {
        _result = result;
        _pendingClientRequestId = null;
        _isSubmitting = false;
      });
    } on LocationFailure catch (e) {
      setState(() {
        _errorMessage = e.message;
        _showOpenLocationSettings = e.openLocationSettings;
        _isSubmitting = false;
      });
    } on AppFailure catch (e) {
      setState(() {
        _errorMessage = e.message;
        if (e.apiCode != null) {
          // Business rejection recorded by server; next attempt gets a fresh clientRequestId.
          _pendingClientRequestId = null;
        }
        _isSubmitting = false;
      });
      if (e.isUnauthorized || e.isAccountDisabled) {
        await ref.read(sessionProvider.notifier).forceExpire(e.message);
      }
    } catch (_) {
      setState(() {
        _errorMessage = 'Không thể thực hiện chấm công. Vui lòng thử lại.';
        _isSubmitting = false;
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final bootstrap = ref.watch(sessionProvider).bootstrap;
    final policy = bootstrap?.policy;
    final biometric = bootstrap?.biometric;
    final faceBlocked = (policy?.requireFace ?? false) && !(biometric?.faceServiceAvailable ?? false);
    final title = widget.isCheckIn ? 'Check-in GPS' : 'Check-out GPS';

    return Scaffold(
      appBar: AppBar(title: Text(title)),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          if (policy != null)
            Card(
              child: Padding(
                padding: const EdgeInsets.all(16),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      'Chính sách: ${policy.policyName}',
                      style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 16),
                    ),
                    const SizedBox(height: 10),
                    Wrap(
                      spacing: 8,
                      runSpacing: 8,
                      children: [
                        AppStatusBadge(
                          label: policy.requireGps
                              ? 'GPS ≤ ${policy.maxGpsAccuracyMeters}m'
                              : 'GPS tùy chọn',
                          tone: policy.requireGps ? AppTone.info : AppTone.neutral,
                        ),
                        AppStatusBadge(
                          label: policy.requireFace ? 'Bắt buộc Face ID' : 'Không cần Face',
                          tone: policy.requireFace ? AppTone.info : AppTone.neutral,
                        ),
                        if (policy.locations.isNotEmpty)
                          AppStatusBadge(
                            label:
                                '${policy.locations.first.locationName} (${policy.locations.first.allowedRadiusMeters}m)',
                            tone: AppTone.success,
                          ),
                      ],
                    ),
                  ],
                ),
              ),
            ),
          const SizedBox(height: 12),
          if (faceBlocked)
            const AppInfoBanner(
              message:
                  'Chính sách hiện tại yêu cầu xác thực khuôn mặt, nhưng Python Face Service (M5.2) chưa được tích hợp. Không thể bỏ qua xác thực khuôn mặt.',
              tone: AppTone.warning,
            ),
          if (_lastFix != null) ...[
            const SizedBox(height: 12),
            Card(
              child: ListTile(
                leading: const CircleAvatar(
                  backgroundColor: AppColors.primarySoft,
                  child: Icon(Icons.my_location, color: AppColors.primaryDark),
                ),
                title: Text(
                  'Tọa độ: ${_lastFix!.latitude.toStringAsFixed(6)}, ${_lastFix!.longitude.toStringAsFixed(6)}',
                  style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 14),
                ),
                subtitle: Text('Độ chính xác GPS: ${_lastFix!.accuracyMeters.toStringAsFixed(1)}m'),
              ),
            ),
          ],
          if (_errorMessage != null) ...[
            const SizedBox(height: 12),
            AppInfoBanner(
              message: _errorMessage!,
              tone: AppTone.error,
              action: (_showOpenAppSettings || _showOpenLocationSettings)
                  ? Wrap(
                      spacing: 8,
                      children: [
                        if (_showOpenAppSettings)
                          OutlinedButton(
                            onPressed: () => ref.read(permissionServiceProvider).openSettings(),
                            child: const Text('Mở Cài đặt ứng dụng'),
                          ),
                        if (_showOpenLocationSettings)
                          OutlinedButton(
                            onPressed: () =>
                                ref.read(locationServiceProvider).openDeviceLocationSettings(),
                            child: const Text('Mở Cài đặt vị trí'),
                          ),
                      ],
                    )
                  : null,
            ),
          ],
          if (_result != null) ...[
            const SizedBox(height: 12),
            Card(
              child: Padding(
                padding: const EdgeInsets.all(16),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Row(
                      children: [
                        const CircleAvatar(
                          backgroundColor: AppColors.successSoft,
                          child: Icon(Icons.check_circle, color: AppColors.success),
                        ),
                        const SizedBox(width: 12),
                        Expanded(
                          child: Text(
                            '${widget.isCheckIn ? 'Check-in' : 'Check-out'} thành công!',
                            style: const TextStyle(
                              fontSize: 16,
                              fontWeight: FontWeight.w700,
                              color: AppColors.success,
                            ),
                          ),
                        ),
                      ],
                    ),
                    const SizedBox(height: 12),
                    Text('Giờ hệ thống: ${DateFormatter.formatIsoDateTime(_result!.eventTime)}'),
                    if (_result!.distanceFromLocationMeters != null)
                      Text('Khoảng cách: ${_result!.distanceFromLocationMeters!.toStringAsFixed(1)}m'),
                    if ((_result!.lateMinutes ?? 0) > 0)
                      Text('Đi muộn: ${_result!.lateMinutes} phút'),
                    if ((_result!.earlyLeaveMinutes ?? 0) > 0)
                      Text('Về sớm: ${_result!.earlyLeaveMinutes} phút'),
                    const SizedBox(height: 14),
                    SizedBox(
                      width: double.infinity,
                      child: OutlinedButton(
                        onPressed: () => context.pop(true),
                        child: const Text('Quay về Trang chủ'),
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ] else ...[
            const SizedBox(height: 20),
            SizedBox(
              width: double.infinity,
              child: FilledButton.icon(
                onPressed: (_isSubmitting || faceBlocked) ? null : _performPunch,
                icon: _isSubmitting
                    ? const SizedBox(
                        height: 18,
                        width: 18,
                        child: CircularProgressIndicator(strokeWidth: 2, color: Colors.white),
                      )
                    : const Icon(Icons.location_on_outlined),
                label: Text(
                  _isSubmitting
                      ? 'Đang lấy vị trí & xác thực...'
                      : (widget.isCheckIn ? 'Xác nhận Check-in' : 'Xác nhận Check-out'),
                ),
              ),
            ),
          ],
        ],
      ),
    );
  }
}
