import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';

import 'cccd_identity.dart';
import 'mrz_parser.dart';

class CccdNfcReader {
  static const _channel = MethodChannel('com.hrms.mobile/nfc_cccd');

  bool get isAndroid =>
      !kIsWeb && defaultTargetPlatform == TargetPlatform.android;

  Future<({bool supported, bool enabled})> availability() async {
    if (!isAndroid) return (supported: false, enabled: false);
    try {
      final result = await _channel.invokeMapMethod<String, bool>(
        'isNfcAvailable',
      );
      return (
        supported: result?['supported'] ?? false,
        enabled: result?['enabled'] ?? false,
      );
    } on MissingPluginException {
      return (supported: false, enabled: false);
    }
  }

  Future<CccdIdentity> read(
    MrzCredentials credentials, {
    required VoidCallback onReading,
  }) async {
    _channel.setMethodCallHandler((call) async {
      if (call.method == 'onNfcReading') onReading();
    });
    try {
      final result = await _channel.invokeMapMethod<Object?, Object?>(
        'startNfcRead',
        credentials.arguments,
      );
      return CccdIdentity.fromJson(result ?? const {});
    } finally {
      _channel.setMethodCallHandler(null);
    }
  }

  Future<void> cancel() async {
    if (!isAndroid) return;
    try {
      await _channel.invokeMethod<void>('cancelNfcRead');
    } on MissingPluginException {
      return;
    } on PlatformException {
      // The native activity can already be shutting down.
      return;
    }
  }
}
