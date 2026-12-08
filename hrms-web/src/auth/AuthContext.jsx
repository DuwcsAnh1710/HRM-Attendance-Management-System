import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  ApiErrorType, getStoredSession, getStoredToken, setStoredSession,
  setTokenRotatedHandler, setUnauthorizedHandler,
} from '../api/client';
import { authApi } from '../api/services';
import { AuthContext } from './useAuth';

export function AuthProvider({ children, onSessionExpired }) {
  const [user, setUser] = useState(null);
  const [token, setToken] = useState(() => getStoredToken());
  const [loading, setLoading] = useState(() => Boolean(getStoredToken()));
  const [authError, setAuthError] = useState('');
  const [retryTick, setRetryTick] = useState(0);
  const hasToken = Boolean(token);

  const clearSession = useCallback(() => {
    setStoredSession(null);
    setToken(null);
    setUser(null);
    setAuthError('');
  }, []);

  useEffect(() => {
    setTokenRotatedHandler(setToken);
    setUnauthorizedHandler(() => {
      clearSession();
      if (typeof onSessionExpired === 'function') {
        onSessionExpired();
      }
    });
    return () => {
      setTokenRotatedHandler(null);
      setUnauthorizedHandler(null);
    };
  }, [clearSession, onSessionExpired]);

  const refreshMe = useCallback(async () => {
    const profile = await authApi.me();
    setUser(profile);
    setAuthError('');
    return profile;
  }, []);

  const retryAuth = useCallback(() => {
    setRetryTick((t) => t + 1);
  }, []);

  useEffect(() => {
    let active = true;
    if (!hasToken) {
      setLoading(false);
      setAuthError('');
      return undefined;
    }
    setLoading(true);
    setAuthError('');
    authApi
      .me()
      .then((profile) => {
        if (active) {
          setUser(profile);
          setAuthError('');
        }
      })
      .catch((err) => {
        if (!active) return;
        if (err?.type === ApiErrorType.UNAUTHORIZED || err?.status === 401) {
          clearSession();
        } else {
          setAuthError(
            err?.message || 'Không kết nối được máy chủ. Vui lòng kiểm tra và thử lại.',
          );
        }
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [hasToken, retryTick, clearSession]);

  const login = useCallback(async ({ username, password }) => {
    const res = await authApi.login({ username, password });
    const jwt = res?.token;
    if (!jwt) {
      throw new Error('Không nhận được token xác thực.');
    }
    setStoredSession(jwt, res.refreshToken);
    setToken(jwt);
    const profile = await authApi.me();
    setUser(profile);
    setAuthError('');
    return profile;
  }, []);

  const logout = useCallback(async () => {
    const session = getStoredSession();
    try {
      if (session) {
        await authApi.logout(session.id);
      }
    } catch {
      // ignore logout network errors when clearing client state
    } finally {
      const current = getStoredSession();
      if (!current || current.id === session?.id) clearSession();
    }
  }, [clearSession]);

  const permissionsKey = (user?.permissions || []).join(',');
  const rolesKey = (user?.roles || []).join(',');

  const hasRole = useCallback(
    (role) => (rolesKey ? rolesKey.split(',').includes(role) : false),
    [rolesKey],
  );

  const hasPermission = useCallback(
    (perm) => (permissionsKey ? permissionsKey.split(',').includes(perm) : false),
    [permissionsKey],
  );

  const hasAnyPermission = useCallback(
    (perms = []) => {
      if (!permissionsKey) return false;
      const list = permissionsKey.split(',');
      return perms.some((p) => list.includes(p));
    },
    [permissionsKey],
  );

  const value = useMemo(() => {
    const roles = rolesKey ? rolesKey.split(',') : [];
    const permissions = permissionsKey ? permissionsKey.split(',') : [];

    const primaryRole = roles.includes('ADMIN')
      ? 'ADMIN'
      : roles.includes('HR')
        ? 'HR'
        : roles.includes('MANAGER')
          ? 'MANAGER'
          : 'EMPLOYEE';

    const defaultHomeRoute = () =>
      hasPermission('REPORT_VIEW') || ['ADMIN', 'HR', 'MANAGER'].includes(primaryRole)
        ? '/dashboard'
        : '/personal';

    return {
      user,
      token,
      loading,
      authError,
      isAuthenticated: Boolean(user && token),
      roles,
      permissions,
      primaryRole,
      hasRole,
      hasPermission,
      hasAnyPermission,
      defaultHomeRoute,
      login,
      logout,
      refreshMe,
      retryAuth,
      clearSession,
    };
  }, [
    user,
    token,
    loading,
    authError,
    rolesKey,
    permissionsKey,
    hasRole,
    hasPermission,
    hasAnyPermission,
    login,
    logout,
    refreshMe,
    retryAuth,
    clearSession,
  ]);

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
