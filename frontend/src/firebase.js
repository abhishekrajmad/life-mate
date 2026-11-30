import { getApp, getApps, initializeApp } from 'firebase/app';
import { getAuth } from 'firebase/auth';

const runtimeFirebaseConfig = window.__LIFEMATE_FIREBASE_CONFIG__ || {};
const firebaseConfig = {
  apiKey: runtimeFirebaseConfig.apiKey || import.meta.env.VITE_FIREBASE_API_KEY,
  authDomain: runtimeFirebaseConfig.authDomain || import.meta.env.VITE_FIREBASE_AUTH_DOMAIN,
  projectId: runtimeFirebaseConfig.projectId || import.meta.env.VITE_FIREBASE_PROJECT_ID,
  appId: runtimeFirebaseConfig.appId || import.meta.env.VITE_FIREBASE_APP_ID,
};

export const firebaseConfigured = Object.values(firebaseConfig).every(
  (value) => typeof value === 'string' && value.trim().length > 0,
);

const firebaseApp = firebaseConfigured
  ? (getApps().length > 0 ? getApp() : initializeApp(firebaseConfig))
  : null;

export const auth = firebaseApp ? getAuth(firebaseApp) : null;
