import axios from 'axios';

import env from '@/config/env';
import { AUTH_UNAUTHORIZED_EVENT, STORAGE_KEYS } from '@/config/constants';
import storage from '@/utils/storage';

const apiClient = axios.create({
  baseURL: env.apiBaseUrl,
  timeout: env.apiTimeout,
  headers: {
    'Content-Type': 'application/json',
    Accept: 'application/json',
  },
});

apiClient.interceptors.request.use((config) => {
  const token = storage.get(STORAGE_KEYS.AUTH_TOKEN);
  if (token && !config.headers.has('Authorization')) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

// A 401 here means wrong credentials or a session that is ending anyway, not that the current one expired
const NOT_A_SESSION_CHECK = ['/auth/login', '/auth/admin/login', '/auth/logout'];

const messageFor = (error) => {
  if (error.response?.data?.message) return error.response.data.message;
  // The dev proxy and nginx answer 5xx without a message when the backend is down
  if (!error.response || error.response.status >= 500) {
    return 'The server could not be reached. Please try again in a moment.';
  }
  return error.message || 'Something went wrong';
};

apiClient.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error.response?.status;

    if (status === 401 && !NOT_A_SESSION_CHECK.includes(error.config?.url)) {
      storage.remove(STORAGE_KEYS.AUTH_TOKEN);
      window.dispatchEvent(new CustomEvent(AUTH_UNAUTHORIZED_EVENT));
    }

    // Normalize so callers always get { status, message, data }
    return Promise.reject({
      status: status ?? 0,
      message: messageFor(error),
      data: error.response?.data,
      isNetworkError: !error.response,
      isCanceled: axios.isCancel(error),
    });
  },
);

export default apiClient;
