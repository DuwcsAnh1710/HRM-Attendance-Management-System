/// Lightweight date/time formatting helpers using Asia/Ho_Chi_Minh (UTC+7).
class DateFormatter {
  DateFormatter._();

  static const Duration _hcmOffset = Duration(hours: 7);

  /// Formats a [DateTime] as `yyyy-MM-dd` for API query parameters and payloads.
  static String formatDate(DateTime date) {
    final y = date.year.toString().padLeft(4, '0');
    final m = date.month.toString().padLeft(2, '0');
    final d = date.day.toString().padLeft(2, '0');
    return '$y-$m-$d';
  }

  /// Formats a [DateTime] as `dd/MM/yyyy` for UI display.
  static String formatDisplayDate(DateTime date) {
    final d = date.day.toString().padLeft(2, '0');
    final m = date.month.toString().padLeft(2, '0');
    final y = date.year.toString().padLeft(4, '0');
    return '$d/$m/$y';
  }

  /// Formats an ISO date (`yyyy-MM-dd`) or ISO timestamp string as `dd/MM/yyyy`.
  static String formatIsoDate(String? isoDate) {
    if (isoDate == null || isoDate.isEmpty) return '--';
    final parsed = DateTime.tryParse(isoDate);
    if (parsed == null) return isoDate;
    final date = isoDate.contains('T') ? parsed.toUtc().add(_hcmOffset) : parsed;
    return formatDisplayDate(date);
  }

  static String formatIsoTimeToHm(String? isoInstant) {
    if (isoInstant == null || isoInstant.isEmpty) return '--:--';
    final parsed = DateTime.tryParse(isoInstant);
    if (parsed == null) return isoInstant;
    final hcm = parsed.toUtc().add(_hcmOffset);
    final hh = hcm.hour.toString().padLeft(2, '0');
    final mm = hcm.minute.toString().padLeft(2, '0');
    return '$hh:$mm';
  }

  static String formatIsoDateTime(String? isoInstant) {
    if (isoInstant == null || isoInstant.isEmpty) return '--';
    final parsed = DateTime.tryParse(isoInstant);
    if (parsed == null) return isoInstant;
    final hcm = parsed.toUtc().add(_hcmOffset);
    return '${formatDisplayDate(hcm)} ${hcm.hour.toString().padLeft(2, '0')}:${hcm.minute.toString().padLeft(2, '0')}';
  }

  static String shortTime(String? hhmmss) {
    if (hhmmss == null || hhmmss.isEmpty) return '--:--';
    return hhmmss.length >= 5 ? hhmmss.substring(0, 5) : hhmmss;
  }
}
