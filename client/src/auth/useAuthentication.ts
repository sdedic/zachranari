import { useEffect, useRef, useState } from 'react';
import * as api from './api';
import type { Credentials, LoginState, RegistrationInput, RegistrationStatus } from './api';

type AuthenticationResult = 'signed-in' | 'confirmation-required' | 'login-required' | 'failed';

export function useAuthentication() {
  const [auth, setAuth] = useState<LoginState | null>(null);
  const [registration, setRegistration] = useState<RegistrationStatus | null>(null);
  const [registrationError, setRegistrationError] = useState('');
  const [registrationAttempt, setRegistrationAttempt] = useState(0);
  const [sessionError, setSessionError] = useState('');
  const [attempt, setAttempt] = useState(0);
  const [busy, setBusy] = useState(false);
  const [formError, setFormError] = useState('');
  const [notice, setNotice] = useState('');
  const operation = useRef(false);
  const sessionRevision = useRef(0);

  function beginOperation() {
    if (operation.current) return false;
    operation.current = true;
    // Ignore session checks started before an account operation (e.g. returning from email).
    sessionRevision.current++;
    setBusy(true);
    return true;
  }

  useEffect(() => {
    const controller = new AbortController();
    let active = true;
    const revision = sessionRevision.current;
    const timer = window.setTimeout(() => controller.abort(), 10000);
    setSessionError('');

    void api.getLoginState(controller.signal)
      .then(state => {
        if (active && revision === sessionRevision.current) setAuth(state);
      })
      .catch(() => {
        if (active && revision === sessionRevision.current) setSessionError('We could not check your sign-in. Please try again.');
      })
      .finally(() => window.clearTimeout(timer));

    return () => {
      active = false;
      window.clearTimeout(timer);
      controller.abort();
    };
  }, [attempt]);

  useEffect(() => {
    let active = true;
    const controller = new AbortController();

    function refresh() {
      if (document.visibilityState !== 'visible' || operation.current) return;
      const revision = sessionRevision.current;
      void api.getLoginState(controller.signal)
        .then(state => {
          if (!active || revision !== sessionRevision.current) return;
          setAuth(state);
          setSessionError('');
        })
        .catch(() => {
          if (active && revision === sessionRevision.current) setSessionError('We could not refresh your sign-in.');
        });
    }

    document.addEventListener('visibilitychange', refresh);
    return () => {
      active = false;
      controller.abort();
      document.removeEventListener('visibilitychange', refresh);
    };
  }, []);

  useEffect(() => {
    setRegistrationError('');
    if (auth?.state !== 'REGISTRATION_PENDING') {
      setRegistration(null);
      return;
    }
    const controller = new AbortController();
    let active = true;
    const revision = sessionRevision.current;
    const timer = window.setTimeout(() => controller.abort(), 10000);
    void api.getRegistrationStatus(auth.userId, controller.signal)
      .then(status => {
        if (active && revision === sessionRevision.current) setRegistration(status);
      })
      .catch(error => {
        if (!active || revision !== sessionRevision.current) return;
        setRegistrationError(error instanceof Error ? error.message : 'Unable to load confirmation details.');
        if (error instanceof api.AccountError && error.status === 401) setAuth({ state: 'ANONYMOUS' });
      })
      .finally(() => window.clearTimeout(timer));
    return () => {
      active = false;
      window.clearTimeout(timer);
      controller.abort();
    };
  }, [auth, registrationAttempt]);

  function clearFeedback() {
    setFormError('');
    setNotice('');
  }

  async function authenticate(credentials: Credentials, registration?: RegistrationInput): Promise<AuthenticationResult> {
    if (!beginOperation()) return 'failed';
    setFormError('');
    let registered = false;

    try {
      if (registration) {
        await api.registerAccount(registration);
        registered = true;
      }
      await api.login(credentials);
      const state = await api.getLoginState();
      if (state.state === 'REGISTRATION_PENDING') {
        setAuth(state);
        setSessionError('');
        setNotice(registered ? 'Your confirmation email is queued for delivery.' : 'Confirm your email to complete registration.');
        return 'confirmation-required';
      }
      if (state.state !== 'AUTHENTICATED') {
        throw new Error('Unable to confirm your sign-in. Please log in again.');
      }
      setAuth(state);
      setSessionError('');
      setNotice(registered
        ? 'Your account is ready. Welcome to the team.'
        : 'Welcome back. You are signed in.');
      return 'signed-in';
    } catch (error) {
      setFormError(error instanceof Error ? error.message : 'Unable to reach base. Please try again.');
      if (registered) {
        setNotice('Your account was created and a confirmation email is queued. Log in to continue.');
        return 'login-required';
      }
      return 'failed';
    } finally {
      operation.current = false;
      setBusy(false);
    }
  }

  function updateRegistration(registration: RegistrationStatus) {
    setRegistration(registration);
  }

  function confirmationError(error: unknown) {
    setFormError(error instanceof Error ? error.message : 'Unable to reach base. Please try again.');
    if (error instanceof api.AccountError) {
      if (error.registration) updateRegistration(error.registration);
      if (error.status === 401) setAuth({ state: 'ANONYMOUS' });
    }
  }

  async function confirmRegistration(token: string): Promise<boolean> {
    if (!beginOperation()) return false;
    clearFeedback();
    try {
      const state = await api.confirmRegistration(token);
      setAuth(state);
      setSessionError('');
      setNotice('Your email is confirmed. Welcome to the team.');
      return true;
    } catch (error) {
      confirmationError(error);
      return false;
    } finally {
      operation.current = false;
      setBusy(false);
    }
  }

  async function resendConfirmation() {
    if (!auth?.userId || !beginOperation()) return;
    clearFeedback();
    try {
      updateRegistration(await api.resendConfirmation(auth.userId));
      setNotice('A new confirmation email is queued. Use the latest code.');
    } catch (error) {
      confirmationError(error);
    } finally {
      operation.current = false;
      setBusy(false);
    }
  }

  async function signOut() {
    if (!beginOperation()) return;
    setFormError('');
    try {
      await api.logout();
      setAuth({ state: 'ANONYMOUS' });
      setNotice('You have been signed out.');
    } catch {
      setFormError('Unable to sign out. Please try again.');
    } finally {
      operation.current = false;
      setBusy(false);
    }
  }

  return {
    auth,
    sessionError,
    registration,
    registrationError,
    retryRegistration: () => setRegistrationAttempt(value => value + 1),
    busy,
    formError,
    notice,
    clearFeedback,
    retrySession: () => setAttempt(value => value + 1),
    signIn: (credentials: Credentials) => authenticate(credentials),
    signUp: (registration: RegistrationInput) => authenticate(registration, registration),
    confirmRegistration,
    resendConfirmation,
    signOut,
  };
}
