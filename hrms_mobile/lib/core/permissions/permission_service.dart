import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:permission_handler/permission_handler.dart';

enum AppPermissionResult { granted, denied, permanentlyDenied }

final permissionServiceProvider = Provider<PermissionService>(
  (ref) => PermissionService(),
);

class PermissionService {
  Future<AppPermissionResult> requestLocation() async {
    final status = await Permission.locationWhenInUse.request();
    if (status.isGranted) return AppPermissionResult.granted;
    if (status.isPermanentlyDenied || status.isRestricted) {
      return AppPermissionResult.permanentlyDenied;
    }
    return AppPermissionResult.denied;
  }

  Future<AppPermissionResult> requestCamera() async {
    final status = await Permission.camera.request();
    if (status.isGranted) return AppPermissionResult.granted;
    if (status.isPermanentlyDenied || status.isRestricted) {
      return AppPermissionResult.permanentlyDenied;
    }
    return AppPermissionResult.denied;
  }

  Future<bool> openSettings() => openAppSettings();
}
