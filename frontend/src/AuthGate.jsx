import { useEffect, useState } from 'react';
import {
  createUserWithEmailAndPassword,
  onAuthStateChanged,
  reload,
  sendEmailVerification,
  sendPasswordResetEmail,
  signInWithEmailAndPassword,
  signOut,
} from 'firebase/auth';
import { apiFetch } from './api';
import { AuthContext } from './authContext';
import { auth, firebaseConfigured } from './firebase';
import PlanningSettings from './PlanningSettings';

const AUTH_ERROR_MESSAGES = {
  'auth/email-already-in-use': 'An account already exists for this email. Sign in instead.',
  'auth/invalid-credential': 'Email or password is incorrect.',
  'auth/invalid-email': 'Enter a valid email address.',
  'auth/network-request-failed': 'Could not reach the authentication service. Check your connection.',
  'auth/operation-not-allowed': 'Email and password sign-in is not enabled for this Firebase project.',
  'auth/too-many-requests': 'Too many attempts. Wait a little and try again.',
  'auth/weak-password': 'Choose a stronger password.',
};

export default function AuthGate({ children }) {
  const [user, setUser] = useState(null);
  const [emailVerified, setEmailVerified] = useState(false);
  const [authLoading, setAuthLoading] = useState(Boolean(auth));
  const [authError, setAuthError] = useState('');
  const [authNotice, setAuthNotice] = useState('');
  const [formMode, setFormMode] = useState('sign-in');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [bootstrapResult, setBootstrapResult] = useState(null);
  const [bootstrapAttempt, setBootstrapAttempt] = useState(0);

  useEffect(() => {
    if (!auth) {
      return undefined;
    }

    return onAuthStateChanged(auth, (nextUser) => {
      setUser(nextUser);
      setEmailVerified(Boolean(nextUser?.emailVerified));
      setAuthError('');
      setAuthLoading(false);
    });
  }, []);

  useEffect(() => {
    if (!user || !emailVerified) {
      return undefined;
    }

    let active = true;

    apiFetch('/onboarding/bootstrap', { method: 'POST' })
      .then((response) => {
        if (!response.ok) {
          throw new Error(`Account setup failed (HTTP ${response.status}).`);
        }
        return apiFetch('/onboarding/settings');
      })
      .then(async (response) => {
        if (!response.ok) {
          throw new Error(`Planning settings could not be loaded (HTTP ${response.status}).`);
        }
        const settings = await response.json();
        if (active) {
          setBootstrapResult({
            userId: user.uid,
            attempt: bootstrapAttempt,
            state: 'ready',
            error: '',
            settings,
          });
        }
      })
      .catch((error) => {
        if (active) {
          setBootstrapResult({
            userId: user.uid,
            attempt: bootstrapAttempt,
            state: 'error',
            error: error.message || 'Account setup failed. Please retry.',
          });
        }
      });

    return () => {
      active = false;
    };
  }, [user, emailVerified, bootstrapAttempt]);

  const currentBootstrapResult = bootstrapResult?.userId === user?.uid
    && bootstrapResult?.attempt === bootstrapAttempt
    ? bootstrapResult
    : null;
  const bootstrapState = currentBootstrapResult?.state || 'loading';
  const bootstrapError = currentBootstrapResult?.error || '';

  const signOutUser = async () => {
    if (auth) await signOut(auth);
  };

  if (!firebaseConfigured) {
    return (
      <AuthMessage
        title="Authentication is not configured"
        message="Create frontend/.env.local from frontend/.env.example, fill in the Firebase web app values, and restart Vite."
      />
    );
  }

  if (authLoading) {
    return <AuthMessage title="Loading your session" message="Checking your sign-in status..." />;
  }

  if (!user) {
    const handleSubmit = async (event) => {
      event.preventDefault();
      setSubmitting(true);
      setAuthError('');
      setAuthNotice('');

      try {
        if (formMode === 'sign-up') {
          const credential = await createUserWithEmailAndPassword(auth, email.trim(), password);
          await sendEmailVerification(credential.user);
          setAuthNotice('Check your email and verify your address before continuing.');
        } else {
          await signInWithEmailAndPassword(auth, email.trim(), password);
        }
      } catch (error) {
        setAuthError(AUTH_ERROR_MESSAGES[error.code] || 'Authentication failed. Please try again.');
      } finally {
        setSubmitting(false);
      }
    };

    const handlePasswordReset = async () => {
      setAuthError('');
      setAuthNotice('');
      if (!email.trim()) {
        setAuthError('Enter your email address first, then request a password reset.');
        return;
      }

      try {
        await sendPasswordResetEmail(auth, email.trim());
        setAuthNotice('If an account exists for that address, a password reset email has been sent.');
      } catch (error) {
        setAuthError(AUTH_ERROR_MESSAGES[error.code] || 'Could not send a password reset email.');
      }
    };

    return (
      <AuthMessage title={formMode === 'sign-up' ? 'Create your Life Mate account' : 'Sign in to Life Mate'}>
        <form onSubmit={handleSubmit} className="space-y-4">
          <label className="block text-sm text-slate-300">
            Email
            <input
              type="email"
              autoComplete="email"
              required
              value={email}
              onChange={(event) => setEmail(event.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-slate-100"
            />
          </label>
          <label className="block text-sm text-slate-300">
            Password
            <input
              type="password"
              autoComplete={formMode === 'sign-up' ? 'new-password' : 'current-password'}
              minLength="6"
              required
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-slate-100"
            />
          </label>
          {authError && <p role="alert" className="text-sm text-rose-300">{authError}</p>}
          {authNotice && <p role="status" className="text-sm text-emerald-300">{authNotice}</p>}
          <button
            type="submit"
            disabled={submitting}
            className="w-full rounded-lg bg-emerald-500 px-4 py-2 font-semibold text-slate-950 disabled:opacity-50"
          >
            {submitting ? 'Please wait...' : formMode === 'sign-up' ? 'Create account' : 'Sign in'}
          </button>
        </form>
        <div className="mt-4 flex flex-wrap items-center justify-between gap-3 text-sm">
          {formMode === 'sign-in' && (
            <button type="button" onClick={handlePasswordReset} className="text-emerald-300 hover:text-emerald-200">
              Reset password
            </button>
          )}
          <button
            type="button"
            onClick={() => {
              setFormMode(formMode === 'sign-in' ? 'sign-up' : 'sign-in');
              setAuthError('');
              setAuthNotice('');
            }}
            className="text-emerald-300 hover:text-emerald-200"
          >
            {formMode === 'sign-in' ? 'Create an account' : 'Already registered? Sign in'}
          </button>
        </div>
      </AuthMessage>
    );
  }

  if (!emailVerified) {
    const resendVerification = async () => {
      setAuthError('');
      setAuthNotice('');
      try {
        await sendEmailVerification(user);
        setAuthNotice('A new verification email has been sent.');
      } catch (error) {
        setAuthError(AUTH_ERROR_MESSAGES[error.code] || 'Could not send a verification email.');
      }
    };

    const checkVerification = async () => {
      setAuthError('');
      setAuthNotice('');
      try {
        await reload(user);
        if (!user.emailVerified) {
          setAuthError('Your email is not verified yet. Check the message in your inbox.');
          return;
        }
        await user.getIdToken(true);
        setEmailVerified(true);
      } catch (error) {
        setAuthError(AUTH_ERROR_MESSAGES[error.code] || 'Could not refresh your verification status.');
      }
    };

    return (
      <AuthMessage title="Verify your email">
        <p className="mb-4 text-sm text-slate-300">
          We sent a verification link to <strong>{user.email}</strong>. Verify it before accessing your financial data.
        </p>
        {authError && <p role="alert" className="mb-3 text-sm text-rose-300">{authError}</p>}
        {authNotice && <p role="status" className="mb-3 text-sm text-emerald-300">{authNotice}</p>}
        <div className="flex flex-wrap gap-3">
          <button type="button" onClick={checkVerification} className="rounded-lg bg-emerald-500 px-4 py-2 font-semibold text-slate-950">
            I verified my email
          </button>
          <button type="button" onClick={resendVerification} className="rounded-lg border border-slate-700 px-4 py-2 text-slate-200">
            Resend email
          </button>
          <button type="button" onClick={signOutUser} className="rounded-lg border border-slate-700 px-4 py-2 text-slate-200">
            Sign out
          </button>
        </div>
      </AuthMessage>
    );
  }

  if (bootstrapState === 'loading') {
    return <AuthMessage title="Preparing your account" message="Setting up your account and default budgets..." />;
  }

  if (bootstrapState === 'error') {
    return (
      <AuthMessage title="Account setup failed">
        <p role="alert" className="mb-4 text-sm text-rose-300">{bootstrapError}</p>
        <div className="flex gap-3">
          <button
            type="button"
            onClick={() => setBootstrapAttempt((attempt) => attempt + 1)}
            className="rounded-lg bg-emerald-500 px-4 py-2 font-semibold text-slate-950"
          >
            Retry setup
          </button>
          <button type="button" onClick={signOutUser} className="rounded-lg border border-slate-700 px-4 py-2 text-slate-200">
            Sign out
          </button>
        </div>
      </AuthMessage>
    );
  }

  const completeInitialSetup = (settings) => {
    setBootstrapResult({
      userId: user.uid,
      attempt: bootstrapAttempt,
      state: 'ready',
      error: '',
      settings,
    });
  };

  return (
    <AuthContext.Provider value={{ user, signOutUser }}>
      {currentBootstrapResult.settings?.setupCompleted
        ? children
        : <PlanningSettings
            key={user.uid}
            initialSettings={currentBootstrapResult.settings}
            isInitialSetup
            onComplete={completeInitialSetup}
          />}
    </AuthContext.Provider>
  );
}

function AuthMessage({ title, message, children }) {
  return (
    <main className="flex min-h-screen items-center justify-center bg-slate-950 px-4 text-slate-100">
      <section className="w-full max-w-md rounded-2xl border border-slate-800 bg-slate-900 p-6 shadow-xl">
        <h1 className="mb-2 text-xl font-semibold">{title}</h1>
        {message && <p className="mb-4 text-sm text-slate-300">{message}</p>}
        {children}
      </section>
    </main>
  );
}
