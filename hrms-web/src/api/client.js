import axios from 'axios';
import { mapApiErrorMessage } from './errorMessages.js';

export const TOKEN_STORAGE_KEY = 'hrms_token';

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

export function setUnauthorizedHandler(fn) {
  unauthorizedHandler = fn;
}

export function getStoredToken() {
  return localStorage.getItem(TOKEN_STORAGE_KEY);
}

export function ignoreForbidden(promise, fallback = null) {
  return promise.catch((err) => {
    if (err?.type === ApiErrorType.FORBIDDEN || err?.status === 403) {
      return fallback;
    }
    throw err;
  });
}

export function setStoredToken(token) {
  if (token) {
    localStorage.setItem(TOKEN_STORAGE_KEY, token);
  } else {
    localStorage.removeItem(TOKEN_STORAGE_KEY);
  }
}

export const apiClient = axios.create({
  baseURL: '/api',
  timeout: 15000,
  headers: {
    'Content-Type': 'application/json',
  },
});

apiClient.interceptors.request.use((config) => {
  const token = getStoredToken();
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

apiClient.interceptors.response.use(
  (response) => {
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
  (error) => {
    const status = error.response?.status || 0;
    const data = error.response?.data;
    const code = data?.code || 0;
    const rawMessage = data?.message || error.message || '';
    const reqUrl = error.config?.url || '';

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

    const isAuthAttempt =
      reqUrl.includes('/auth/log-in') || reqUrl.includes('/auth/introspect');

    if (status === 401 || code === 1006) {
      if (!isAuthAttempt) {
        setStoredToken(null);
        if (typeof unauthorizedHandler === 'function') {
          unauthorizedHandler();
        }
      }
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
  const qs = query.toString();
  const url = `/api${path}${qs ? `?${qs}` : ''}`;

  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 15000);
  try {
    const token = getStoredToken();
    const res = await fetch(url, {
      method: 'GET',
      headers: {
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
      },
      signal: controller.signal,
    });

    if (!res.ok) {
      let data = null;
      try {
        data = await res.json();
      } catch {
        data = null;
      }
      const code = data?.code || 0;
      const rawMessage = data?.message || res.statusText || '';
      if (res.status === 401 || code === 1006) {
        setStoredToken(null);
        if (typeof unauthorizedHandler === 'function') {
          unauthorizedHandler();
        }
        throw new ApiError({
          status: res.status,
          code: code || 1006,
          type: ApiErrorType.UNAUTHORIZED,
          rawMessage,
          message: 'Phiên đăng nhập không hợp lệ hoặc đã hết hạn.',
        });
      }
      if (res.status === 403 || code === 1010) {
        throw new ApiError({
          status: res.status,
          code: code || 1010,
          type: ApiErrorType.FORBIDDEN,
          rawMessage,
          message: mapApiErrorMessage(code || 1010, rawMessage, res.status),
        });
      }
      if (res.status >= 500 && (!data || data?.errorType === ApiErrorType.NETWORK)) {
        throw new ApiError({
          status: res.status,
          code: 0,
          type: ApiErrorType.NETWORK,
          rawMessage,
          message: 'Không kết nối được máy chủ. Vui lòng kiểm tra và thử lại.',
        });
      }
      throw new ApiError({
        status: res.status,
        code,
        type: res.status >= 500 ? ApiErrorType.SERVER_ERROR : ApiErrorType.BUSINESS,
        rawMessage,
        message: mapApiErrorMessage(code, rawMessage, res.status),
      });
    }

    const blob = await res.blob();
    const disp = res.headers.get('content-disposition') || '';
    const match = disp.match(/filename="?([^"]+)"?/i);
    const filename = match?.[1] || fallbackFilename;
    triggerBlobDownload(blob, filename);
    return filename;
  } catch (err) {
    if (err?.name === 'AbortError') {
      throw new ApiError({
        status: 408,
        code: 0,
        type: ApiErrorType.TIMEOUT,
        rawMessage: 'timeout',
        message: 'Hết thời gian chờ phản hồi từ máy chủ (15 giây). Vui lòng thử lại.',
      });
    }
    if (err instanceof ApiError) throw err;
    throw new ApiError({
      status: 0,
      code: 0,
      type: ApiErrorType.NETWORK,
      rawMessage: err?.message || '',
      message: 'Không kết nối được máy chủ. Vui lòng kiểm tra và thử lại.',
    });
  } finally {
    clearTimeout(timer);
  }
}
