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
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

apiClient.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error.response?.status;

    if (status === 401) {
      storage.remove(STORAGE_KEYS.AUTH_TOKEN);
      window.dispatchEvent(new CustomEvent(AUTH_UNAUTHORIZED_EVENT));
    }

    // Normalize so callers always get { status, message, data }
    return Promise.reject({
      status: status ?? 0,
      message: error.response?.data?.message || error.message || 'Something went wrong',
      data: error.response?.data,
      isNetworkError: !error.response,
      isCanceled: axios.isCancel(error),
    });
  },
);

export default apiClient;
