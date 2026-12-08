import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../core/auth/session_provider.dart';
import '../../core/error/app_failure.dart';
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
    return PopScope(
      canPop: !_sending,
      child: Scaffold(
        appBar: AppBar(title: const Text('Cập nhật CCCD qua NFC')),
        body: SafeArea(
          child: ListView(
            padding: const EdgeInsets.all(16),
            children: [
              if (availability == null)
                const Center(child: CircularProgressIndicator())
              else if (!availability.supported)
                Text(
                  _reader.isAndroid
                      ? 'Điện thoại này không hỗ trợ NFC để đọc CCCD.'
                      : 'Tính năng đọc CCCD qua NFC hiện hỗ trợ điện thoại Android có NFC.',
                )
              else if (_identity != null)
                ..._preview(context, _identity!)
              else if (_credentials != null)
                ..._readStep(context)
              else
                ..._mrzStep(context),
              if (_error != null)
                Padding(
                  padding: const EdgeInsets.only(top: 12),
                  child: Text(
                    _error!,
                    style: TextStyle(
                      color: Theme.of(context).colorScheme.error,
                    ),
                  ),
                ),
            ],
          ),
        ),
      ),
    );
  }

  List<Widget> _mrzStep(BuildContext context) => [
    Text('1. Đọc thông tin MRZ', style: Theme.of(context).textTheme.titleLarge),
    const SizedBox(height: 8),
    const Text(
      'Quét ba dòng MRZ ở mặt sau thẻ hoặc nhập thông tin in trên MRZ.',
    ),
    const SizedBox(height: 16),
    FilledButton.icon(
      onPressed: _scanMrz,
      icon: const Icon(Icons.document_scanner_outlined),
      label: const Text('Quét MRZ bằng camera'),
    ),
    TextButton(
      onPressed: () => setState(() => _manual = !_manual),
      child: Text(_manual ? 'Ẩn nhập tay' : 'Nhập tay thông tin MRZ'),
    ),
    if (_manual) ...[
      _digits(_number, '9 số cuối CCCD', 9),
      _digits(_birth, 'Ngày sinh (YYMMDD)', 6),
      _digits(_expiry, 'Ngày hết hạn (YYMMDD)', 6),
      FilledButton(onPressed: _submitManualMrz, child: const Text('Tiếp tục')),
    ],
  ];

  Widget _digits(TextEditingController controller, String label, int length) =>
      Padding(
        padding: const EdgeInsets.only(bottom: 8),
        child: TextField(
          controller: controller,
          keyboardType: TextInputType.number,
          inputFormatters: [FilteringTextInputFormatter.digitsOnly],
          maxLength: length,
          autocorrect: false,
          enableSuggestions: false,
          decoration: InputDecoration(labelText: label),
        ),
      );

  List<Widget> _readStep(BuildContext context) => [
    Text('2. Áp thẻ CCCD', style: Theme.of(context).textTheme.titleLarge),
    const SizedBox(height: 8),
    const Text('Áp thẻ vào mặt lưng điện thoại và giữ yên đến khi đọc xong.'),
    if (_availability?.enabled == false)
      const Text('Bật NFC trong Cài đặt điện thoại trước khi bắt đầu.'),
    const SizedBox(height: 16),
    if (_reading) ...[
      const LinearProgressIndicator(),
      const SizedBox(height: 8),
      Text(_readingChip ? 'Đang đọc chip…' : 'Đang chờ thẻ…'),
      OutlinedButton(onPressed: _reader.cancel, child: const Text('Hủy đọc')),
    ] else ...[
      FilledButton(onPressed: _readCard, child: const Text('Bắt đầu đọc NFC')),
      TextButton(
        onPressed: () => setState(() {
          _credentials = null;
          _error = null;
        }),
        child: const Text('Sửa thông tin MRZ'),
      ),
    ],
  ];

  List<Widget> _preview(BuildContext context, CccdIdentity identity) {
    final employee = ref.watch(sessionProvider).bootstrap?.employee;
    return [
      Text(
        '3. Kiểm tra và xác nhận',
        style: Theme.of(context).textTheme.titleLarge,
      ),
      const SizedBox(height: 8),
      const Text('Kiểm tra dữ liệu từ chip trước khi gửi cập nhật hồ sơ.'),
      _field('Số CCCD', identity.cccdNumber, employee?.cccdNumber),
      _field('Họ và tên', identity.fullName, employee?.fullName),
      _field('Ngày sinh', identity.dateOfBirth, null),
      _field(
        'Giới tính',
        identity.gender == 'F'
            ? 'Nữ'
            : identity.gender == 'M'
            ? 'Nam'
            : 'Khác',
        null,
      ),
      _field('Quốc tịch', identity.nationality, employee?.nationality),
      _field('Quê quán', identity.placeOfOrigin, employee?.placeOfOrigin),
      _field(
        'Nơi thường trú',
        identity.permanentAddress,
        employee?.permanentAddress,
      ),
      _field('Ngày cấp', identity.cccdIssueDate, employee?.cccdIssueDate),
      _field('Ngày hết hạn', identity.cccdExpiryDate, employee?.cccdExpiryDate),
      const SizedBox(height: 12),
      FilledButton(
        onPressed: _sending ? null : _send,
        child: Text(_sending ? 'Đang cập nhật…' : 'Xác nhận cập nhật'),
      ),
      TextButton(
        onPressed: _sending
            ? null
            : () => setState(() {
                _identity = null;
                _error = null;
              }),
        child: const Text('Đọc lại thẻ'),
      ),
    ];
  }

  Widget _field(String label, String? value, String? existing) => ListTile(
    contentPadding: EdgeInsets.zero,
    title: Text(label),
    subtitle: Text(
      existing != null && value != null && existing != value
          ? 'Hiện tại: $existing\nTừ chip: $value'
          : value ?? 'Không có dữ liệu từ chip',
    ),
  );
}
