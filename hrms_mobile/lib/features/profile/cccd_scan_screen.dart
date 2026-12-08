import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../core/auth/session_provider.dart';
import '../../core/error/app_failure.dart';
import '../../core/utils/date_formatter.dart';
import 'cccd_identity.dart';
import 'cccd_nfc_reader.dart';
import 'mrz_camera_screen.dart';
import 'mrz_parser.dart';
import 'profile_repository.dart';

class CccdScanScreen extends ConsumerStatefulWidget {
  const CccdScanScreen({super.key});

  @override
  ConsumerState<CccdScanScreen> createState() => _CccdScanScreenState();
}

class _CccdScanScreenState extends ConsumerState<CccdScanScreen> {
  final _reader = CccdNfcReader();
  final _number = TextEditingController();
  final _birth = TextEditingController();
  final _expiry = TextEditingController();

  ({bool supported, bool enabled})? _availability;
  MrzCredentials? _credentials;
  CccdIdentity? _identity;
  bool _manual = false;
  bool _reading = false;
  bool _readingChip = false;
  bool _sending = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    unawaited(_checkAvailability());
  }

  Future<void> _checkAvailability() async {
    try {
      final availability = await _reader.availability();
      if (mounted) setState(() => _availability = availability);
    } on PlatformException {
      if (mounted) {
        setState(() => _availability = (supported: false, enabled: false));
      }
    }
  }

  @override
  void dispose() {
    if (_reading) unawaited(_reader.cancel());
    _number.dispose();
    _birth.dispose();
    _expiry.dispose();
    super.dispose();
  }

  void _setCredentials(MrzCredentials credentials) {
    setState(() {
      _credentials = credentials;
      _identity = null;
      _error = null;
    });
    _number.clear();
    _birth.clear();
    _expiry.clear();
  }

  Future<void> _scanMrz() async {
    final result = await Navigator.of(context).push<MrzCameraResult>(
      MaterialPageRoute(builder: (_) => const MrzCameraScreen()),
    );
    if (!mounted || result == null) return;
    switch (result) {
      case MrzCaptured(:final credentials):
        _setCredentials(credentials);
      case MrzManualEntry():
        setState(() {
          _manual = true;
          _error = null;
        });
    }
  }

  void _submitManualMrz() {
    try {
      _setCredentials(
        MrzCredentials.manual(_number.text, _birth.text, _expiry.text),
      );
    } on FormatException catch (error) {
      setState(() => _error = error.message);
    }
  }

  Future<void> _readCard() async {
    final credentials = _credentials;
    if (credentials == null || _reading) return;
    setState(() {
      _reading = true;
      _readingChip = false;
      _error = null;
    });
    try {
      final identity = await _reader.read(
        credentials,
        onReading: () {
          if (mounted) setState(() => _readingChip = true);
        },
      );
      if (mounted) setState(() => _identity = identity);
    } on PlatformException catch (error) {
      if (!mounted || error.code == 'CANCELLED') return;
      setState(
        () => _error = switch (error.code) {
          'NFC_DISABLED' =>
            'NFC đang tắt. Hãy bật NFC trong Cài đặt và thử lại.',
          'NFC_UNSUPPORTED' => 'Thiết bị này không hỗ trợ đọc CCCD qua NFC.',
          'AUTH_FAILED' =>
            'Khóa MRZ không khớp. Kiểm tra số giấy tờ và hai ngày trên MRZ.',
          'TAG_LOST' =>
            'Mất kết nối với thẻ. Giữ yên thẻ sát mặt lưng rồi thử lại.',
          'TIMEOUT' => 'Hết thời gian đọc thẻ. Hãy áp lại thẻ và thử lần nữa.',
          'INCOMPLETE_ID' =>
            'Chip chưa cung cấp số CCCD đầy đủ. Hãy thử đọc lại.',
          'NOT_CCCD' => 'Dữ liệu chip không khớp MRZ CCCD đã nhập.',
          _ => 'Không đọc được CCCD. Hãy thử lại.',
        },
      );
    } on FormatException catch (error) {
      if (mounted) setState(() => _error = error.message);
    } on MissingPluginException {
      if (mounted) {
        setState(() => _error = 'Thiết bị này không hỗ trợ đọc CCCD qua NFC.');
      }
    } finally {
      if (mounted) setState(() => _reading = false);
    }
  }

  Future<void> _send() async {
    final identity = _identity;
    if (identity == null || _sending) return;
    setState(() {
      _sending = true;
      _error = null;
    });
    try {
      await ref.read(profileRepositoryProvider).updateIdentityFromNfc(identity);
      if (!mounted) return;
      await ref.read(sessionProvider.notifier).refreshBootstrap();
      if (mounted &&
          ref.read(sessionProvider).status == SessionStatus.authenticated) {
        context.pop(true);
      }
    } on AppFailure catch (error) {
      if (!mounted) return;
      setState(
        () => _error = switch (error.apiCode) {
          1092 => 'CCCD đã hết hạn. Vui lòng dùng thẻ còn hiệu lực.',
          1090 ||
          1094 ||
          1095 => 'Dữ liệu CCCD sai định dạng. Vui lòng đọc lại thẻ.',
          1091 || 1093 =>
            'Số CCCD bị trùng hoặc thông tin lệch hồ sơ. Vui lòng liên hệ HR.',
          _ when error.statusCode == 409 =>
            'Thông tin CCCD xung đột. Vui lòng liên hệ HR.',
          _ when error.statusCode == 400 =>
            'Dữ liệu CCCD không hợp lệ. Vui lòng kiểm tra thẻ.',
          _ => error.message,
        },
      );
    } finally {
      if (mounted) setState(() => _sending = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final availability = _availability;
    final currentStep = _identity != null
        ? 3
        : _credentials != null
        ? 2
        : 1;

    return PopScope(
      canPop: !_sending,
      child: Scaffold(
        appBar: AppBar(title: const Text('Cập nhật CCCD qua NFC')),
        body: SafeArea(
          child: ListView(
            padding: const EdgeInsets.all(16),
            children: [
              if (availability == null)
                const Padding(
                  padding: EdgeInsets.symmetric(vertical: 48),
                  child: Center(child: CircularProgressIndicator()),
                )
              else if (!availability.supported)
                Card(
                  child: Padding(
                    padding: const EdgeInsets.all(20),
                    child: Row(
                      children: [
                        Icon(
                          Icons.nfc_outlined,
                          size: 32,
                          color: Theme.of(context).colorScheme.outline,
                        ),
                        const SizedBox(width: 14),
                        Expanded(
                          child: Text(
                            _reader.isAndroid
                                ? 'Điện thoại này không hỗ trợ NFC để đọc CCCD.'
                                : 'Tính năng đọc CCCD qua NFC hiện hỗ trợ điện thoại Android có NFC.',
                          ),
                        ),
                      ],
                    ),
                  ),
                )
              else ...[
                _StepIndicator(currentStep: currentStep),
                const SizedBox(height: 16),
                if (_identity != null)
                  ..._preview(context, _identity!)
                else if (_credentials != null)
                  ..._readStep(context)
                else
                  ..._mrzStep(context),
              ],
              if (_error != null) ...[
                const SizedBox(height: 14),
                Container(
                  padding: const EdgeInsets.all(12),
                  decoration: BoxDecoration(
                    color: Theme.of(context).colorScheme.errorContainer,
                    borderRadius: BorderRadius.circular(12),
                  ),
                  child: Row(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Icon(
                        Icons.error_outline,
                        color: Theme.of(context).colorScheme.onErrorContainer,
                        size: 20,
                      ),
                      const SizedBox(width: 10),
                      Expanded(
                        child: Text(
                          _error!,
                          style: TextStyle(
                            color: Theme.of(
                              context,
                            ).colorScheme.onErrorContainer,
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }

  List<Widget> _mrzStep(BuildContext context) {
    final theme = Theme.of(context);
    return [
      Card(
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  CircleAvatar(
                    backgroundColor: theme.colorScheme.primaryContainer,
                    child: Icon(
                      Icons.document_scanner_outlined,
                      color: theme.colorScheme.onPrimaryContainer,
                    ),
                  ),
                  const SizedBox(width: 12),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          'Bước 1: Đọc mã MRZ',
                          style: theme.textTheme.titleMedium?.copyWith(
                            fontWeight: FontWeight.w600,
                          ),
                        ),
                        const SizedBox(height: 2),
                        Text(
                          'Dùng để tạo khóa bảo mật mở chip NFC',
                          style: theme.textTheme.bodySmall?.copyWith(
                            color: theme.colorScheme.onSurfaceVariant,
                          ),
                        ),
                      ],
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 12),
              const Text(
                'Đưa 3 dòng ký tự ở mép dưới mặt sau thẻ CCCD vào khung camera, hoặc nhập tay 3 thông tin in trên dòng MRZ.',
              ),
              const SizedBox(height: 16),
              SizedBox(
                width: double.infinity,
                child: FilledButton.icon(
                  onPressed: _scanMrz,
                  icon: const Icon(Icons.photo_camera_outlined),
                  label: const Text('Quét MRZ bằng camera'),
                ),
              ),
              const SizedBox(height: 8),
              SizedBox(
                width: double.infinity,
                child: OutlinedButton.icon(
                  onPressed: () => setState(() => _manual = !_manual),
                  icon: Icon(
                    _manual ? Icons.expand_less : Icons.keyboard_alt_outlined,
                  ),
                  label: Text(
                    _manual ? 'Ẩn nhập tay' : 'Nhập tay thông tin MRZ',
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
      if (_manual) ...[
        const SizedBox(height: 12),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  'Thông tin trên dòng MRZ',
                  style: theme.textTheme.titleSmall?.copyWith(
                    fontWeight: FontWeight.w600,
                  ),
                ),
                const SizedBox(height: 12),
                _digits(
                  _number,
                  '9 số cuối CCCD',
                  9,
                  'Lấy 9 chữ số cuối của số CCCD (VD: 345678901)',
                ),
                _digits(
                  _birth,
                  'Ngày sinh (YYMMDD)',
                  6,
                  '2 số năm + 2 số tháng + 2 số ngày (VD: 960418)',
                ),
                _digits(
                  _expiry,
                  'Ngày hết hạn (YYMMDD)',
                  6,
                  '2 số năm + 2 số tháng + 2 số ngày (VD: 360418)',
                ),
                const SizedBox(height: 4),
                SizedBox(
                  width: double.infinity,
                  child: FilledButton(
                    onPressed: _submitManualMrz,
                    child: const Text('Tiếp tục sang bước NFC'),
                  ),
                ),
              ],
            ),
          ),
        ),
      ],
    ];
  }

  Widget _digits(
    TextEditingController controller,
    String label,
    int length,
    String helper,
  ) => Padding(
    padding: const EdgeInsets.only(bottom: 12),
    child: TextField(
      controller: controller,
      keyboardType: TextInputType.number,
      inputFormatters: [FilteringTextInputFormatter.digitsOnly],
      maxLength: length,
      autocorrect: false,
      enableSuggestions: false,
      decoration: InputDecoration(
        labelText: label,
        helperText: helper,
        border: const OutlineInputBorder(),
      ),
    ),
  );

  List<Widget> _readStep(BuildContext context) {
    final theme = Theme.of(context);
    final creds = _credentials!;
    return [
      Card(
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  CircleAvatar(
                    backgroundColor: theme.colorScheme.primaryContainer,
                    child: Icon(
                      _reading ? Icons.contactless : Icons.nfc,
                      color: theme.colorScheme.onPrimaryContainer,
                    ),
                  ),
                  const SizedBox(width: 12),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          'Bước 2: Áp thẻ CCCD vào NFC',
                          style: theme.textTheme.titleMedium?.copyWith(
                            fontWeight: FontWeight.w600,
                          ),
                        ),
                        const SizedBox(height: 2),
                        Text(
                          'MRZ hợp lệ • 9 số cuối: ${creds.documentNumber}',
                          style: theme.textTheme.bodySmall?.copyWith(
                            color: Colors.green.shade700,
                            fontWeight: FontWeight.w500,
                          ),
                        ),
                      ],
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 14),
              Container(
                width: double.infinity,
                padding: const EdgeInsets.all(16),
                decoration: BoxDecoration(
                  color: theme.colorScheme.surfaceContainerHighest.withValues(
                    alpha: 0.45,
                  ),
                  borderRadius: BorderRadius.circular(12),
                ),
                child: Column(
                  children: [
                    Icon(
                      _reading ? Icons.contactless_outlined : Icons.nfc,
                      size: 48,
                      color: _reading
                          ? theme.colorScheme.primary
                          : theme.colorScheme.onSurfaceVariant,
                    ),
                    const SizedBox(height: 10),
                    Text(
                      _reading
                          ? (_readingChip
                                ? 'Đang đọc dữ liệu chip… vui lòng giữ yên thẻ'
                                : 'Đang chờ thẻ CCCD… đặt thẻ sát phần trên mặt lưng')
                          : 'Đặt mặt sau thẻ CCCD sát phần trên mặt lưng điện thoại (gần cụm camera) và giữ yên 2–3 giây.',
                      textAlign: TextAlign.center,
                      style: theme.textTheme.bodyMedium,
                    ),
                    if (_reading) ...[
                      const SizedBox(height: 12),
                      const LinearProgressIndicator(),
                    ],
                  ],
                ),
              ),
              if (_availability?.enabled == false) ...[
                const SizedBox(height: 12),
                Container(
                  padding: const EdgeInsets.all(10),
                  decoration: BoxDecoration(
                    color: Colors.amber.withValues(alpha: 0.16),
                    borderRadius: BorderRadius.circular(8),
                  ),
                  child: const Row(
                    children: [
                      Icon(Icons.warning_amber_rounded, color: Colors.amber),
                      SizedBox(width: 8),
                      Expanded(
                        child: Text(
                          'NFC đang tắt. Hãy bật NFC trong Cài đặt điện thoại trước khi bắt đầu.',
                        ),
                      ),
                    ],
                  ),
                ),
              ],
              const SizedBox(height: 16),
              if (_reading)
                SizedBox(
                  width: double.infinity,
                  child: OutlinedButton.icon(
                    onPressed: _reader.cancel,
                    icon: const Icon(Icons.close),
                    label: const Text('Hủy đọc NFC'),
                  ),
                )
              else ...[
                SizedBox(
                  width: double.infinity,
                  child: FilledButton.icon(
                    onPressed: _readCard,
                    icon: const Icon(Icons.nfc),
                    label: const Text('Bắt đầu đọc NFC'),
                  ),
                ),
                const SizedBox(height: 8),
                SizedBox(
                  width: double.infinity,
                  child: OutlinedButton(
                    onPressed: () => setState(() {
                      _credentials = null;
                      _error = null;
                    }),
                    child: const Text('Quét / nhập lại MRZ'),
                  ),
                ),
              ],
            ],
          ),
        ),
      ),
    ];
  }

  List<Widget> _preview(BuildContext context, CccdIdentity identity) {
    final employee = ref.watch(sessionProvider).bootstrap?.employee;
    final theme = Theme.of(context);
    return [
      Text(
        'Bước 3: Kiểm tra và xác nhận',
        style: theme.textTheme.titleMedium?.copyWith(
          fontWeight: FontWeight.w600,
        ),
      ),
      const SizedBox(height: 4),
      Text(
        'Đối chiếu thông tin đọc từ chip CCCD trước khi lưu vào hồ sơ.',
        style: theme.textTheme.bodySmall?.copyWith(
          color: theme.colorScheme.onSurfaceVariant,
        ),
      ),
      const SizedBox(height: 12),
      Card(
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
          child: Column(
            children: [
              _field('Số CCCD', identity.cccdNumber, employee?.cccdNumber),
              const Divider(height: 1),
              _field('Họ và tên', identity.fullName, employee?.fullName),
              const Divider(height: 1),
              _field(
                'Ngày sinh',
                DateFormatter.formatIsoDate(identity.dateOfBirth),
                null,
              ),
              const Divider(height: 1),
              _field(
                'Giới tính',
                identity.gender == 'F'
                    ? 'Nữ'
                    : identity.gender == 'M'
                    ? 'Nam'
                    : 'Khác',
                null,
              ),
              const Divider(height: 1),
              _field('Quốc tịch', identity.nationality, employee?.nationality),
              const Divider(height: 1),
              _field('Quê quán', identity.placeOfOrigin, employee?.placeOfOrigin),
              const Divider(height: 1),
              _field(
                'Nơi thường trú',
                identity.permanentAddress,
                employee?.permanentAddress,
              ),
              const Divider(height: 1),
              _field(
                'Ngày cấp',
                DateFormatter.formatIsoDate(identity.cccdIssueDate),
                employee?.cccdIssueDate != null
                    ? DateFormatter.formatIsoDate(employee?.cccdIssueDate)
                    : null,
              ),
              const Divider(height: 1),
              _field(
                'Ngày hết hạn',
                DateFormatter.formatIsoDate(identity.cccdExpiryDate),
                employee?.cccdExpiryDate != null
                    ? DateFormatter.formatIsoDate(employee?.cccdExpiryDate)
                    : null,
              ),
            ],
          ),
        ),
      ),
      const SizedBox(height: 16),
      SizedBox(
        width: double.infinity,
        child: FilledButton.icon(
          onPressed: _sending ? null : _send,
          icon: _sending
              ? const SizedBox(
                  width: 16,
                  height: 16,
                  child: CircularProgressIndicator(
                    strokeWidth: 2,
                    color: Colors.white,
                  ),
                )
              : const Icon(Icons.verified_user_outlined),
          label: Text(_sending ? 'Đang cập nhật…' : 'Xác nhận cập nhật'),
        ),
      ),
      const SizedBox(height: 8),
      SizedBox(
        width: double.infinity,
        child: OutlinedButton(
          onPressed: _sending
              ? null
              : () => setState(() {
                  _identity = null;
                  _error = null;
                }),
          child: const Text('Đọc lại thẻ'),
        ),
      ),
    ];
  }

  Widget _field(String label, String? value, String? existing) {
    final changed = existing != null && value != null && existing != value;
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 10),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          SizedBox(
            width: 112,
            child: Text(
              label,
              style: TextStyle(
                color: Theme.of(context).colorScheme.onSurfaceVariant,
                fontSize: 13,
              ),
            ),
          ),
          const SizedBox(width: 8),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  value ?? 'Không có dữ liệu từ chip',
                  style: const TextStyle(fontWeight: FontWeight.w500),
                ),
                if (changed)
                  Padding(
                    padding: const EdgeInsets.only(top: 2),
                    child: Text(
                      'Hồ sơ hiện tại: $existing',
                      style: TextStyle(
                        fontSize: 12,
                        color: Colors.orange.shade800,
                      ),
                    ),
                  ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _StepIndicator extends StatelessWidget {
  const _StepIndicator({required this.currentStep});

  final int currentStep;

  @override
  Widget build(BuildContext context) {
    const steps = ['1. Quét MRZ', '2. Đọc NFC', '3. Xác nhận'];
    final theme = Theme.of(context);
    return Row(
      children: [
        for (var i = 0; i < steps.length; i++) ...[
          if (i > 0) const SizedBox(width: 6),
          Expanded(
            child: Container(
              padding: const EdgeInsets.symmetric(vertical: 8, horizontal: 6),
              decoration: BoxDecoration(
                color: (i + 1) <= currentStep
                    ? theme.colorScheme.primaryContainer
                    : theme.colorScheme.surfaceContainerHighest.withValues(
                        alpha: 0.5,
                      ),
                borderRadius: BorderRadius.circular(8),
              ),
              child: Text(
                steps[i],
                textAlign: TextAlign.center,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: TextStyle(
                  fontSize: 12,
                  fontWeight: (i + 1) == currentStep
                      ? FontWeight.w700
                      : FontWeight.w500,
                  color: (i + 1) <= currentStep
                      ? theme.colorScheme.onPrimaryContainer
                      : theme.colorScheme.onSurfaceVariant,
                ),
              ),
            ),
          ),
        ],
      ],
    );
  }
}
