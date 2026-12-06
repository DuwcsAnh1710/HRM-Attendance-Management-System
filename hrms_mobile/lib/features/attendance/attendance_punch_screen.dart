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
import '../../core/utils/date_formatter.dart';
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
                      style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 16),
                    ),
                    const SizedBox(height: 8),
                    Text('GPS: ${policy.requireGps ? 'Bắt buộc (sai số ≤ ${policy.maxGpsAccuracyMeters}m)' : 'Không bắt buộc'}'),
                    Text('Khuôn mặt: ${policy.requireFace ? 'Bắt buộc' : 'Không bắt buộc'}'),
                    if (policy.locations.isNotEmpty) ...[
                      const SizedBox(height: 6),
                      Text(
                        'Địa điểm hợp lệ: ${policy.locations.first.locationName} '
                        '(bán kính ${policy.locations.first.allowedRadiusMeters}m)',
                      ),
                    ],
                  ],
                ),
              ),
            ),
          const SizedBox(height: 12),
          if (faceBlocked)
            Card(
              color: Colors.orange.shade50,
              child: const Padding(
                padding: EdgeInsets.all(16),
                child: Text(
                  'Chính sách hiện tại yêu cầu xác thực khuôn mặt, nhưng Python Face Service (M5.2) chưa được tích hợp. '
                  'Không thể bỏ qua xác thực khuôn mặt.',
                ),
              ),
            ),
          if (_lastFix != null) ...[
            const SizedBox(height: 12),
            Card(
              child: ListTile(
                leading: const Icon(Icons.my_location, color: Colors.indigo),
                title: Text(
                  'Tọa độ: ${_lastFix!.latitude.toStringAsFixed(6)}, ${_lastFix!.longitude.toStringAsFixed(6)}',
                ),
                subtitle: Text('Độ chính xác GPS: ${_lastFix!.accuracyMeters.toStringAsFixed(1)}m'),
              ),
            ),
          ],
          if (_errorMessage != null) ...[
            const SizedBox(height: 12),
            Card(
              color: Colors.red.shade50,
              child: Padding(
                padding: const EdgeInsets.all(16),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(_errorMessage!, style: TextStyle(color: Colors.red.shade900)),
                    if (_showOpenAppSettings)
                      TextButton(
                        onPressed: () => ref.read(permissionServiceProvider).openSettings(),
                        child: const Text('Mở Cài đặt ứng dụng'),
                      ),
                    if (_showOpenLocationSettings)
                      TextButton(
                        onPressed: () => ref.read(locationServiceProvider).openDeviceLocationSettings(),
                        child: const Text('Mở Cài đặt vị trí'),
                      ),
                  ],
                ),
              ),
            ),
          ],
          if (_result != null) ...[
            const SizedBox(height: 12),
            Card(
              color: Colors.green.shade50,
              child: Padding(
                padding: const EdgeInsets.all(16),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      '${widget.isCheckIn ? 'Check-in' : 'Check-out'} thành công!',
                      style: TextStyle(
                        fontSize: 16,
                        fontWeight: FontWeight.bold,
                        color: Colors.green.shade900,
                      ),
                    ),
                    const SizedBox(height: 8),
                    Text('Giờ hệ thống: ${DateFormatter.formatIsoDateTime(_result!.eventTime)}'),
                    if (_result!.distanceFromLocationMeters != null)
                      Text('Khoảng cách: ${_result!.distanceFromLocationMeters!.toStringAsFixed(1)}m'),
                    if ((_result!.lateMinutes ?? 0) > 0)
                      Text('Đi muộn: ${_result!.lateMinutes} phút'),
                    if ((_result!.earlyLeaveMinutes ?? 0) > 0)
                      Text('Về sớm: ${_result!.earlyLeaveMinutes} phút'),
                    const SizedBox(height: 12),
                    OutlinedButton(
                      onPressed: () => context.pop(true),
                      child: const Text('Quay về Trang chủ'),
                    ),
                  ],
                ),
              ),
            ),
          ] else ...[
            const SizedBox(height: 24),
            FilledButton.icon(
              onPressed: (_isSubmitting || faceBlocked) ? null : _performPunch,
              style: FilledButton.styleFrom(padding: const EdgeInsets.symmetric(vertical: 14)),
              icon: _isSubmitting
                  ? const SizedBox(
                      height: 18,
                      width: 18,
                      child: CircularProgressIndicator(strokeWidth: 2),
                    )
                  : const Icon(Icons.location_on_outlined),
              label: Text(
                _isSubmitting
                    ? 'Đang lấy vị trí & xác thực...'
                    : (widget.isCheckIn ? 'Xác nhận Check-in' : 'Xác nhận Check-out'),
              ),
            ),
          ],
        ],
      ),
    );
  }
}
