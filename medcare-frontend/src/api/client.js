import axios from 'axios';
import { API_BASE_URL } from '../config/apiBase.js';

const api = axios.create({
  baseURL: API_BASE_URL,
  headers: {
    'Content-Type': 'application/json',
  },
});

api.interceptors.request.use((config) => {
  const token = localStorage.getItem('medcare_token');
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

api.interceptors.response.use(
  (response) => {
    const contentType = String(response.headers?.['content-type'] || '').toLowerCase();
    const isBlob = response.config?.responseType === 'blob';
    if (!isBlob && contentType.includes('text/html')) {
      const err = new Error(
        'Backend API is not connected yet. Set VITE_API_BASE_URL in Netlify to your deployed Spring Boot backend URL.'
      );
      err.response = {
        status: 503,
        data: {
          message:
            'Backend API is not connected yet. Set VITE_API_BASE_URL in Netlify to your deployed Spring Boot backend URL.',
        },
      };
      return Promise.reject(err);
    }
    return response;
  },
  (error) => {
    const status = error.response?.status;
    const isAuthEndpoint =
      error.config?.url?.startsWith('/auth/login') ||
      error.config?.url?.startsWith('/auth/register');

    if (status === 401 && !isAuthEndpoint) {
      const msg = extractErrorMessage(
        error,
        'Your login session has expired. Please sign in again.'
      );
      localStorage.removeItem('medcare_token');
      localStorage.removeItem('medcare_user');
      sessionStorage.setItem('medcare_auth_notice', msg);
      if (window.location.pathname !== '/login' && window.location.pathname !== '/register') {
        window.location.href = '/login?reason=expired';
      }
    }
    return Promise.reject(error);
  }
);

export function extractErrorMessage(err, fallback = 'Something went wrong. Please try again.') {
  if (!err) return fallback;
  if (!err.response) {
    return 'Unable to reach the server. Please check your connection and try again.';
  }

  const { status, data } = err.response;

  if (data && typeof data === 'object') {
    const msg = typeof data.message === 'string' && data.message.trim()
      ? data.message.trim()
      : typeof data.error === 'string' && data.error.trim()
        ? data.error.trim()
        : null;

    if (data.details && typeof data.details === 'object' && !Array.isArray(data.details)) {
      const detailValues = Object.values(data.details).filter(Boolean);
      if (detailValues.length > 0 && msg && !msg.includes(detailValues[0])) {
        return `${msg}: ${detailValues.join('; ')}`;
      }
    }

    if (msg) return msg;
  }

  if (status === 401) return 'Your login session has expired. Please sign in again.';
  if (status === 403) return 'You do not have permission to perform this action.';
  if (status === 404) return 'The requested item was not found.';
  if (status === 409) return 'This action conflicts with existing data.';
  if (status === 413) return 'Uploaded file is too large (max 10MB).';
  if (status === 429) return 'Too many requests. Please wait a moment and try again.';
  if (status >= 500) return 'An unexpected server error occurred. Please try again later.';

  return fallback;
}

export default api;
