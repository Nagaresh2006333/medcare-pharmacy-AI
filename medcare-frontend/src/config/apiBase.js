// Empty in local dev (uses Vite proxy for /api and /uploads).
// Set VITE_API_BASE_URL in Netlify (e.g. https://medcare-backend.onrender.com) for production.
export const API_ORIGIN = (import.meta.env.VITE_API_BASE_URL || '').trim().replace(/\/+$/, '');
export const API_BASE_URL = `${API_ORIGIN}/api`;

export function resolveBackendUrl(path) {
  if (!path) return path;
  if (path.startsWith('http://') || path.startsWith('https://') || path.startsWith('data:')) {
    return path;
  }
  return `${API_ORIGIN}${path.startsWith('/') ? '' : '/'}${path}`;
}
