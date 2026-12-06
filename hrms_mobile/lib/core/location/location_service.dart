import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:geolocator/geolocator.dart';

class GpsFix {
  final double latitude;
  final double longitude;
  final double accuracyMeters;

  const GpsFix({
    required this.latitude,
    required this.longitude,
    required this.accuracyMeters,
  });
}

class LocationFailure implements Exception {
  final String message;
  final bool openLocationSettings;

  const LocationFailure(this.message, {this.openLocationSettings = false});

  @override
  String toString() => message;
}

final locationServiceProvider = Provider<LocationService>(
  (ref) => LocationService(),
);

class LocationService {
  Future<GpsFix> getCurrentFix() async {
    final enabled = await Geolocator.isLocationServiceEnabled();
    if (!enabled) {
      throw const LocationFailure(
        'Dịch vụ vị trí (GPS) đang tắt. Vui lòng bật GPS để chấm công.',
        openLocationSettings: true,
      );
    }

    final position = await Geolocator.getCurrentPosition(
      locationSettings: const LocationSettings(
        accuracy: LocationAccuracy.high,
        timeLimit: Duration(seconds: 15),
      ),
    );

    return GpsFix(
      latitude: position.latitude,
      longitude: position.longitude,
      accuracyMeters: position.accuracy,
    );
  }

  Future<bool> openDeviceLocationSettings() => Geolocator.openLocationSettings();
}
