import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../features/attendance/attendance_punch_screen.dart';
import '../../features/biometric/biometric_screen.dart';
import '../../features/biometric/face_capture_screen.dart';
import '../../features/dashboard/home_shell_screen.dart';
import '../../features/login/login_screen.dart';
import '../../features/login/splash_screen.dart';
import '../../features/profile/profile_screen.dart';
import '../../features/profile/cccd_scan_screen.dart';
import '../auth/session_provider.dart';

class AppRoutes {
  AppRoutes._();

  static const splash = '/splash';
  static const login = '/login';
  static const dashboard = '/dashboard';
  static const profile = '/profile';
  static const cccdScan = '/profile/nfc-cccd';
  static const punch = '/punch';
  static const biometric = '/biometric';
  static const faceCapture = '/biometric/capture';
}

final appRouterProvider = Provider<GoRouter>((ref) {
  final refreshNotifier = RouterRefreshNotifier(ref);
  ref.onDispose(refreshNotifier.dispose);

  return GoRouter(
    initialLocation: AppRoutes.splash,
    refreshListenable: refreshNotifier,
    redirect: (context, state) {
      final session = ref.read(sessionProvider);
      final loc = state.matchedLocation;

      if (session.status == SessionStatus.initial) {
        return loc == AppRoutes.splash ? null : AppRoutes.splash;
      }
      if (session.status == SessionStatus.unauthenticated) {
        return loc == AppRoutes.login ? null : AppRoutes.login;
      }
      if (session.status == SessionStatus.authenticated) {
        if (loc == AppRoutes.splash || loc == AppRoutes.login) {
          return AppRoutes.dashboard;
        }
      }
      return null;
    },
    routes: [
      GoRoute(
        path: AppRoutes.splash,
        builder: (_, __) => const SplashScreen(),
      ),
      GoRoute(
        path: AppRoutes.login,
        builder: (_, __) => const LoginScreen(),
      ),
      GoRoute(
        path: AppRoutes.dashboard,
        builder: (_, __) => const HomeShellScreen(),
      ),
      GoRoute(
        path: AppRoutes.profile,
        builder: (_, __) => const ProfileScreen(),
      ),
      GoRoute(
        path: AppRoutes.cccdScan,
        builder: (_, __) => const CccdScanScreen(),
      ),
      GoRoute(
        path: AppRoutes.punch,
        builder: (_, state) {
          final isCheckIn = state.uri.queryParameters['type'] != 'out';
          return AttendancePunchScreen(isCheckIn: isCheckIn);
        },
      ),
      GoRoute(
        path: AppRoutes.biometric,
        builder: (_, __) => const BiometricScreen(),
      ),
      GoRoute(
        path: AppRoutes.faceCapture,
        builder: (_, __) => const FaceCaptureScreen(),
      ),
    ],
  );
});
