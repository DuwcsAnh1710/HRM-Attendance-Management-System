import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../shared/models/bootstrap_models.dart';
import '../error/app_failure.dart';
import '../network/dio_client.dart';
import '../storage/secure_storage_service.dart';
import 'auth_repository.dart';

enum SessionStatus { initial, authenticated, unauthenticated }

class SessionState {
  final SessionStatus status;
  final MobileBootstrap? bootstrap;
  final bool isBusy;
  final String? errorMessage;

  const SessionState({
    required this.status,
    this.bootstrap,
    this.isBusy = false,
    this.errorMessage,
  });

  const SessionState.initial() : this(status: SessionStatus.initial);

  SessionState copyWith({
    SessionStatus? status,
    MobileBootstrap? bootstrap,
    bool? isBusy,
    String? errorMessage,
    bool clearError = false,
    bool clearBootstrap = false,
  }) {
    return SessionState(
      status: status ?? this.status,
      bootstrap: clearBootstrap ? null : (bootstrap ?? this.bootstrap),
      isBusy: isBusy ?? this.isBusy,
      errorMessage: clearError ? null : (errorMessage ?? this.errorMessage),
    );
  }
}

final Provider<SecureStorageService> secureStorageProvider =
    Provider<SecureStorageService>((ref) => SecureStorageService());

final Provider<DioClient> dioClientProvider = Provider<DioClient>((ref) {
  final storage = ref.watch(secureStorageProvider);
  final client = DioClient(storage);
  client.onUnauthorized = () {
    ref.read(sessionProvider.notifier)._markExpired();
  };
  return client;
});

final Provider<AuthRepository> authRepositoryProvider =
    Provider<AuthRepository>((ref) {
      return AuthRepository(ref.watch(dioClientProvider));
    });

final StateNotifierProvider<SessionNotifier, SessionState> sessionProvider =
    StateNotifierProvider<SessionNotifier, SessionState>(
      (ref) => SessionNotifier(
        ref.watch(secureStorageProvider),
        ref.watch(authRepositoryProvider),
      ),
    );

class SessionNotifier extends StateNotifier<SessionState> {
  final SecureStorageService _storage;
  final AuthRepository _authRepository;

  SessionNotifier(this._storage, this._authRepository)
    : super(const SessionState.initial());

  Future<void> restoreSession() async {
    final token = await _storage.readToken();
    if (token == null || token.isEmpty) {
      state = const SessionState(status: SessionStatus.unauthenticated);
      return;
    }

    try {
      final bootstrap = await _authRepository.fetchBootstrap();
      state = SessionState(
        status: SessionStatus.authenticated,
        bootstrap: bootstrap,
      );
    } on AppFailure catch (e) {
      await _storage.clearToken();
      state = SessionState(
        status: SessionStatus.unauthenticated,
        errorMessage: e.isUnauthorized || e.isAccountDisabled
            ? e.message
            : null,
      );
    } catch (_) {
      await _storage.clearToken();
      state = const SessionState(status: SessionStatus.unauthenticated);
    }
  }

  Future<bool> login(String email, String password) async {
    state = state.copyWith(isBusy: true, clearError: true);
    try {
      final tokens = await _authRepository.login(
        email: email,
        password: password,
      );
      await _storage.writeSession(tokens);
      final bootstrap = await _authRepository.fetchBootstrap();
      state = SessionState(
        status: SessionStatus.authenticated,
        bootstrap: bootstrap,
      );
      return true;
    } on AppFailure catch (e) {
      await _storage.clearToken();
      state = SessionState(
        status: SessionStatus.unauthenticated,
        errorMessage: e.message,
      );
      return false;
    } catch (_) {
      await _storage.clearToken();
      state = const SessionState(
        status: SessionStatus.unauthenticated,
        errorMessage: 'Không thể đăng nhập. Vui lòng thử lại.',
      );
      return false;
    }
  }

  Future<void> refreshBootstrap() async {
    if (state.status != SessionStatus.authenticated) return;
    try {
      final bootstrap = await _authRepository.fetchBootstrap();
      state = state.copyWith(bootstrap: bootstrap, clearError: true);
    } on AppFailure catch (e) {
      if (e.isUnauthorized || e.isAccountDisabled) {
        await forceExpire(e.message);
      }
    }
  }

  Future<void> logout() async {
    state = state.copyWith(isBusy: true);
    try {
      await _authRepository.logout();
    } catch (_) {
      // Best-effort remote revocation; always clear local token.
    } finally {
      await _storage.clearToken();
      state = const SessionState(status: SessionStatus.unauthenticated);
    }
  }

  Future<void> forceExpire([String? message]) async {
    await _storage.clearToken();
    _markExpired(message);
  }

  void _markExpired([String? message]) {
    state = SessionState(
      status: SessionStatus.unauthenticated,
      errorMessage:
          message ?? 'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.',
    );
  }
}

/// Bridges Riverpod [SessionNotifier] state changes to GoRouter's [Listenable].
class RouterRefreshNotifier extends ChangeNotifier {
  RouterRefreshNotifier(Ref ref) {
    ref.listen<SessionState>(sessionProvider, (_, __) {
      notifyListeners();
    });
  }
}
