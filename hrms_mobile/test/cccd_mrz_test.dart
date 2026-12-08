import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:hrms_mobile/features/profile/cccd_identity.dart';
import 'package:hrms_mobile/features/profile/cccd_scan_screen.dart';
import 'package:hrms_mobile/features/profile/mrz_parser.dart';

void main() {
  testWidgets(
    'iOS shows the Android-only message without invoking NFC',
    (tester) async {
      await tester.pumpWidget(
        const ProviderScope(child: MaterialApp(home: CccdScanScreen())),
      );
      await tester.pumpAndSettle();
      expect(
        find.text(
          'Tính năng đọc CCCD qua NFC hiện hỗ trợ điện thoại Android có NFC.',
        ),
        findsOneWidget,
      );
      expect(find.text('Quét MRZ bằng camera'), findsNothing);
    },
    variant: const TargetPlatformVariant({TargetPlatform.iOS}),
  );

  const mrz =
      'IDVNM3456789013<<<<<<<<<<<<<<<\n'
      '9604180F3604188VNM<<<<<<<<<<<0\n'
      'NGUYEN<<THI<AN<<<<<<<<<<<<<<<<';

  test('extracts TD1 document and dates only when all three checks pass', () {
    final parsed = MrzParser.parse(mrz);
    expect(parsed?.documentNumber, '345678901');
    expect(parsed?.dateOfBirth, '960418');
    expect(parsed?.dateOfExpiry, '360418');
    expect(
      MrzParser.parse(mrz.replaceFirst('3456789013', '3456789014')),
      isNull,
    );
    expect(MrzParser.parse(mrz.replaceFirst('9604180', '9604181')), isNull);
    expect(MrzParser.parse(mrz.replaceFirst('3604188', '3604189')), isNull);
    expect(MrzParser.parse(mrz.replaceFirst('IDVNM', 'IDXXX')), isNull);
  });

  test('normalizes OCR spaces, chevrons, and digits in TD1 numeric fields', () {
    final ocr = mrz
        .replaceFirst('3456789013', '34567 89OI 3')
        .replaceFirst('9604180', '96O4I8O')
        .replaceFirst('3604188', '36O4I88')
        .replaceFirst('NGUYEN<<', 'NGUYEN«')
        .replaceFirst('THI<AN', 'THI ‹ AN')
        .replaceAll('\n', '\r\n')
        .toLowerCase();

    expect(MrzParser.parse(ocr)?.arguments, MrzParser.parse(mrz)?.arguments);
    expect(MrzParser.parse(ocr.replaceFirst('89oi 3', '89oi 4')), isNull);
  });

  test('keeps letters in name fields and rejects digits or truncated rows', () {
    expect(MrzParser.parse(mrz.replaceFirst('NGUYEN', 'NGUY0N')), isNull);
    expect(MrzParser.parse(mrz.replaceFirst('IDVNM', '1DVNM')), isNull);
    expect(MrzParser.parse(mrz.replaceFirst('NGUYEN<<', 'NGUYEN<')), isNull);
    expect(
      MrzParser.parse(mrz.replaceFirst('NGUYEN<<THI<AN', 'HOANG««THI<AN<')),
      isNotNull,
    );
  });

  test(
    'manual entry rejects malformed document numbers and impossible dates',
    () {
      expect(
        () => MrzCredentials.manual('12345678', '960418', '360418'),
        throwsFormatException,
      );
      expect(
        () => MrzCredentials.manual('345678901', '960431', '360418'),
        throwsFormatException,
      );
      expect(
        MrzCredentials.manual(' 345678901 ', '960418', '360418').arguments,
        {
          'documentNumber': '345678901',
          'dateOfBirth': '960418',
          'dateOfExpiry': '360418',
        },
      );
    },
  );

  test('NFC payload uses a full CCCD and omits unavailable optional data', () {
    final payload = {
      'cccdNumber': '012345678901',
      'fullName': 'Nguyễn Thị An',
      'gender': 'F',
      'dateOfBirth': '1996-04-18',
      'cccdExpiryDate': '2036-04-18',
    };
    expect(CccdIdentity.fromJson(payload).toRequest(), payload);
    expect(
      () => CccdIdentity.fromJson({...payload, 'cccdNumber': '345678901'}),
      throwsFormatException,
    );
  });
}
