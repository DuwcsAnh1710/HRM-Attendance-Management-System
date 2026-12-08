class MrzCredentials {
  final String documentNumber;
  final String dateOfBirth;
  final String dateOfExpiry;

  const MrzCredentials._(
    this.documentNumber,
    this.dateOfBirth,
    this.dateOfExpiry,
  );

  factory MrzCredentials.manual(
    String documentNumber,
    String dateOfBirth,
    String dateOfExpiry,
  ) {
    final number = documentNumber.trim();
    final birth = dateOfBirth.trim();
    final expiry = dateOfExpiry.trim();
    if (!RegExp(r'^[0-9]{9}$').hasMatch(number)) {
      throw const FormatException('Nhập đúng 9 số cuối CCCD như trên dãy MRZ.');
    }
    if (!_isMrzDate(birth) || !_isMrzDate(expiry)) {
      throw const FormatException('Nhập ngày hợp lệ theo định dạng YYMMDD.');
    }
    return MrzCredentials._(number, birth, expiry);
  }

  Map<String, String> get arguments => {
    'documentNumber': documentNumber,
    'dateOfBirth': dateOfBirth,
    'dateOfExpiry': dateOfExpiry,
  };
}

class MrzParser {
  static final _whitespace = RegExp(r'\s+');
  static final _chevrons = RegExp('[«»‹›〈〉＜＞]');

  static MrzCredentials? parse(String text) {
    final lines = text
        .toUpperCase()
        .split(RegExp(r'\r\n?|\n'))
        .map(_normalizeLine)
        .where((line) => line.isNotEmpty)
        .toList();
    final alphabet = RegExp(r'^[A-Z0-9<]{30}$');
    for (var index = 0; index + 2 < lines.length; index++) {
      final first = _normalizeDigits(lines[index], 5, 15);
      final second = _normalizeDigits(
        _normalizeDigits(lines[index + 1], 0, 7),
        8,
        15,
      );
      final third = lines[index + 2];
      if (!first.startsWith('IDVNM') ||
          ![first, second, third].every(alphabet.hasMatch) ||
          !RegExp(r'^[A-Z]+[A-Z<]*$').hasMatch(third)) {
        continue;
      }
      final number = first.substring(5, 14);
      final birth = second.substring(0, 6);
      final expiry = second.substring(8, 14);
      if (!RegExp(r'^[0-9]{9}$').hasMatch(number) ||
          !_isMrzDate(birth) ||
          !_isMrzDate(expiry) ||
          !_matchesDigit(number, first[14]) ||
          !_matchesDigit(birth, second[6]) ||
          !_matchesDigit(expiry, second[14])) {
        continue;
      }
      return MrzCredentials._(number, birth, expiry);
    }
    return null;
  }

  static String _normalizeLine(String raw) {
    var line = raw.replaceAll(_whitespace, '');
    var missing = 30 - line.length;
    // OCR may read either one filler or two adjacent fillers as a guillemet.
    // Use the TD1 row width to disambiguate it.
    for (final match in _chevrons.allMatches(line).toList().reversed) {
      final doubleFiller = missing > 0 && ('«»'.contains(match[0]!));
      line = line.replaceRange(
        match.start,
        match.end,
        doubleFiller ? '<<' : '<',
      );
      if (doubleFiller) missing--;
    }
    return line;
  }

  static String _normalizeDigits(String line, int start, int end) {
    if (line.length != 30) return line;
    final digits = line
        .substring(start, end)
        .replaceAll('O', '0')
        .replaceAll('I', '1');
    return line.replaceRange(start, end, digits);
  }

  static bool _matchesDigit(String value, String digit) {
    const weights = [7, 3, 1];
    var sum = 0;
    for (var index = 0; index < value.length; index++) {
      sum += (value.codeUnitAt(index) - 48) * weights[index % 3];
    }
    return digit == (sum % 10).toString();
  }
}

bool _isMrzDate(String value) {
  if (!RegExp(r'^[0-9]{6}$').hasMatch(value)) return false;
  final year = 2000 + int.parse(value.substring(0, 2));
  final month = int.parse(value.substring(2, 4));
  final day = int.parse(value.substring(4, 6));
  final date = DateTime.utc(year, month, day);
  return date.year == year && date.month == month && date.day == day;
}
