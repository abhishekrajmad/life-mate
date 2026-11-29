import { auth } from './firebase';

const API_BASE = (import.meta.env.VITE_API_BASE_URL || '/api/v1').replace(/\/+$/, '');

export async function apiFetch(path, options = {}) {
  const user = auth?.currentUser;
  if (!user?.emailVerified) {
    throw new Error('Sign in with a verified email address to continue.');
  }

  const token = await user.getIdToken();
  const headers = new Headers(options.headers || {});
  headers.set('Authorization', `Bearer ${token}`);

  const normalizedPath = path.startsWith('/') ? path : `/${path}`;
  return fetch(`${API_BASE}${normalizedPath}`, {
    ...options,
    headers,
  });
}
