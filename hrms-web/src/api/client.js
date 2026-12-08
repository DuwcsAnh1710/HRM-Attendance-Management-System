import axios from 'axios';
import { API_BASE_URL } from '../config/env.js';
import { mapApiErrorMessage } from './errorMessages.js';

export const TOKEN_STORAGE_KEY = 'hrms_token';
const SESSION_STORAGE_KEY = 'hrms_session';
const SESSION_LOCK = 'hrms-session-refresh';
const PUBLIC_AUTH_PATHS = new Set([
  '/auth/log-in', '/auth/refresh', '/auth/introspect', '/auth/forgot-password', '/auth/reset-password',
]);
const AUTH_PATHS_WITHOUT_RETRY = new Set([...PUBLIC_AUTH_PATHS, '/auth/logout', '/auth/log-out']);

export const ApiErrorType = {
  NETWORK: 'NETWORK',
  TIMEOUT: 'TIMEOUT',
  UNAUTHORIZED: 'UNAUTHORIZED',
  FORBIDDEN: 'FORBIDDEN',
  SERVER_ERROR: 'SERVER_ERROR',
  BUSINESS: 'BUSINESS',
};

export class ApiError extends Error {
  constructor({
    status = 0,
    code = 0,
    type = ApiErrorType.BUSINESS,
    message = '',
    rawMessage = '',
  }) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
    this.type = type;
    this.rawMessage = rawMessage;
  }
}

let unauthorizedHandler = null;
let tokenRotatedHandler = null;
let refreshPromise = null;
let refreshingSessionId = null;
let signingOutSessionId = null;

export function setUnauthorizedHandler(fn) {
  unauthorizedHandler = fn;
}

export function setTokenRotatedHandler(fn) {
  tokenRotatedHandler = fn;
}

export function getStoredSession() {
  const raw = localStorage.getItem(SESSION_STORAGE_KEY);
  if (raw !== null) {
    try {
      const session = JSON.parse(raw);
      return typeof session?.id === 'string' && typeof session.token === 'string' ? session : null;
    } catch {
      return null;
    }
  }
  const token = localStorage.getItem(TOKEN_STORAGE_KEY);
  return token ? { id: token, token, refreshToken: null } : null;
}

export function getStoredToken() {
  return getStoredSession()?.token ?? null;
}

export function setStoredSession(token, refreshToken) {
  if (token) {
    const id = Array.from(globalThis.crypto.getRandomValues(new Uint8Array(16)), (byte) =>
      byte.toString(16).padStart(2, '0'),
    ).join('');
    localStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ id, token, refreshToken }));
  } else {
    localStorage.removeItem(SESSION_STORAGE_KEY);
  }
  localStorage.removeItem(TOKEN_STORAGE_KEY);
}

export function ignoreForbidden(promise, fallback = null) {
  return promise.catch((err) => {
    if (err?.type === ApiErrorType.FORBIDDEN || err?.status === 403) {
      return fallback;
    }
    throw err;
  });
}

const clientOptions = {
  baseURL: API_BASE_URL,
  timeout: 15000,
  headers: {
    'Content-Type': 'application/json',
  },
};

export const apiClient = axios.create(clientOptions);
const refreshClient = axios.create(clientOptions);

function authPath(config) {
  return (config?.url || '').split(/[?#]/, 1)[0]
    .replace(/^https?:\/\/[^/]+/i, '').replace(/^\/api(?=\/)/, '').replace(/\/+$/, '');
}

function withSessionLock(action) {
  // Web Locks serialize rotations between tabs sharing localStorage.
  return globalThis.navigator?.locks?.request(SESSION_LOCK, action) ?? action();
}

function expireSession(session) {
  const current = getStoredSession();
  if (!current || current.id !== session.id || current.token !== session.token) return;
  setStoredSession(null);
  unauthorizedHandler?.();
}

async function rotate(sessionId, failedToken) {
  const current = getStoredSession();
  if (!current || current.id !== sessionId || signingOutSessionId === sessionId) return null;
  if (current.token !== failedToken) return current.token;
  if (!current.refreshToken) {
    expireSession(current);
    return null;
  }

  try {
    const { data } = await refreshClient.post('/auth/refresh', { refreshToken: current.refreshToken });
    const { token, refreshToken } = data?.result ?? {};
    if (data?.code !== 1000 || typeof token !== 'string' || !token ||
        typeof refreshToken !== 'string' || !refreshToken) {
      throw new Error('Invalid refresh response');
    }
    const latest = getStoredSession();
    if (latest?.id !== sessionId || latest.token !== current.token) return null;
    localStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify({ id: sessionId, token, refreshToken }));
    tokenRotatedHandler?.(token);
    return token;
  } catch {
    expireSession(current);
    return null;
  }
}

function recoverToken(config) {
  const session = getStoredSession();
  const failedToken = config.headers.get('Authorization')?.replace(/^Bearer /i, '');
  if (!session || session.id !== config._sessionId || signingOutSessionId === session.id) return null;
  if (refreshPromise && refreshingSessionId === session.id) return refreshPromise;
  if (session.token !== failedToken) return session.token;
  const start = () => withSessionLock(() => rotate(session.id, failedToken));
  const flight = Promise.resolve().then(start).finally(() => {
    if (refreshPromise === flight) {
      refreshPromise = null;
      refreshingSessionId = null;
    }
  });
  refreshingSessionId = session.id;
  refreshPromise = flight;
  return flight;
}

export async function revokeStoredSession(sessionId) {
  signingOutSessionId = sessionId;
  await withSessionLock(async () => {
    // A refresh without Web Locks may already be in flight in this tab.
    if (!globalThis.navigator?.locks && refreshingSessionId === sessionId) await refreshPromise;
    const current = getStoredSession();
    if (!current || current.id !== sessionId) return;
    try {
      await refreshClient.post('/auth/logout', current.refreshToken ? { refreshToken: current.refreshToken } : undefined,
        { headers: { Authorization: `Bearer ${current.token}` } });
    } finally {
      if (getStoredSession()?.id === sessionId) setStoredSession(null);
    }
  });
}

apiClient.interceptors.request.use((config) => {
  if (PUBLIC_AUTH_PATHS.has(authPath(config))) return config;
  const session = getStoredSession();
  if (config._retried && (session?.id !== config._sessionId || session?.id === signingOutSessionId)) {
    throw new axios.CanceledError('Session changed before retry');
  }
  if (session?.token) {
    config._sessionId = session.id;
    config.headers.set('Authorization', `Bearer ${session.token}`);
  }
  return config;
});

apiClient.interceptors.response.use(
  (response) => {
    if (response.config.rawResponse) return response;
    const payload = response.data;
    if (payload && typeof payload === 'object' && 'code' in payload) {
      if (payload.code !== 1000) {
        return Promise.reject(
          new ApiError({
            status: response.status,
            code: payload.code,
            type: ApiErrorType.BUSINESS,
            rawMessage: payload.message,
            message: mapApiErrorMessage(payload.code, payload.message, response.status),
          }),
        );
      }
      return payload.result;
    }
    return payload;
  },
  async (error) => {
    const status = error.response?.status || 0;
    const config = error.config;
    const isAuthAttempt = AUTH_PATHS_WITHOUT_RETRY.has(authPath(config));
    if (status === 401 && config?._sessionId && !isAuthAttempt && !config._retried && !config.signal?.aborted) {
      const token = await recoverToken(config);
      if (token) {
        config._retried = true;
        config.headers.set('Authorization', `Bearer ${token}`);
        return apiClient(config);
      }
    }
    let data = error.response?.data;
    if (data instanceof Blob) {
      const text = await data.text();
      try {
        data = JSON.parse(text);
      } catch {
        data = text;
      }
    }
    const code = data?.code || 0;
    const rawMessage = data?.message || error.message || '';

    const isTimeout =
      error.code === 'ECONNABORTED' ||
      error.code === 'ETIMEDOUT' ||
      /timeout/i.test(rawMessage);

    if (isTimeout) {
      return Promise.reject(
        new ApiError({
          status: 408,
          code: 0,
          type: ApiErrorType.TIMEOUT,
          rawMessage,
          message: 'Hết thời gian chờ phản hồi từ máy chủ (15 giây). Vui lòng thử lại.',
        }),
      );
    }

    const isEmptyProxyError =
      status >= 500 && (!data || (typeof data === 'string' && !data.trim()));
    if (!error.response || data?.errorType === ApiErrorType.NETWORK || isEmptyProxyError) {
      return Promise.reject(
        new ApiError({
          status: status || 0,
          code: 0,
          type: ApiErrorType.NETWORK,
          rawMessage,
          message: 'Không kết nối được máy chủ. Vui lòng kiểm tra và thử lại.',
        }),
      );
    }

    if (status === 401 || code === 1006) {
      return Promise.reject(
        new ApiError({
          status,
          code: code || 1006,
          type: ApiErrorType.UNAUTHORIZED,
          rawMessage,
          message: isAuthAttempt
            ? mapApiErrorMessage(code || 1006, rawMessage, status)
            : 'Phiên đăng nhập không hợp lệ hoặc đã hết hạn.',
        }),
      );
    }

    if (status === 403 || code === 1010) {
      return Promise.reject(
        new ApiError({
          status,
          code: code || 1010,
          type: ApiErrorType.FORBIDDEN,
          rawMessage,
          message: mapApiErrorMessage(code || 1010, rawMessage, status),
        }),
      );
    }

    if (status >= 500) {
      return Promise.reject(
        new ApiError({
          status,
          code,
          type: ApiErrorType.SERVER_ERROR,
          rawMessage,
          message: mapApiErrorMessage(code, rawMessage, status),
        }),
      );
    }

    return Promise.reject(
      new ApiError({
        status,
        code,
        type: ApiErrorType.BUSINESS,
        rawMessage,
        message: mapApiErrorMessage(code, rawMessage, status),
      }),
    );
  },
);

export function triggerBlobDownload(blob, filename) {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

export async function downloadCsv(path, params = {}, fallbackFilename = 'report.csv') {
  const query = new URLSearchParams();
  Object.entries(params || {}).forEach(([k, v]) => {
    if (v !== undefined && v !== null && String(v).trim() !== '') {
      query.set(k, String(v));
    }
  });

  const response = await apiClient.get(path, { params: query, responseType: 'blob', rawResponse: true });
  const disposition = response.headers.get('content-disposition') || '';
  const filename = disposition.match(/filename="?([^"]+)"?/i)?.[1] || fallbackFilename;
  triggerBlobDownload(response.data, filename);
  return filename;
}
