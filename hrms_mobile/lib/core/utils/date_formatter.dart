/// Lightweight date/time formatting helpers using Asia/Ho_Chi_Minh (UTC+7).
class DateFormatter {
  DateFormatter._();

  static const Duration _hcmOffset = Duration(hours: 7);

  static String formatDate(DateTime date) {
    final y = date.year.toString().padLeft(4, '0');
    final m = date.month.toString().padLeft(2, '0');
    final d = date.day.toString().padLeft(2, '0');
    return '$y-$m-$d';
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
    return '${formatDate(hcm)} ${hcm.hour.toString().padLeft(2, '0')}:${hcm.minute.toString().padLeft(2, '0')}';
  }

  static String shortTime(String? hhmmss) {
    if (hhmmss == null || hhmmss.isEmpty) return '--:--';
    return hhmmss.length >= 5 ? hhmmss.substring(0, 5) : hhmmss;
  }
}
