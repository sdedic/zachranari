import { apiFetch } from '../../api/http';
import { AccountError } from '..';
import { parseLoginFailure, loginFailureMessage } from './loginFailure';

// BEGIN server-side structures: account requests and responses.
export type AuthenticationState = 'ANONYMOUS' | 'REGISTRATION_PENDING' | 'AUTHENTICATED';

// The server omits identity for anonymous sessions and supplies it for signed-in sessions.
export type LoginState =
  | { state: 'ANONYMOUS'; username?: never; userId?: never }
  | { state: 'REGISTRATION_PENDING' | 'AUTHENTICATED'; username: string; userId: string };

export type Credentials = {
  username: string;
  password: string;
};

export type RegistrationInput = Credentials & { email: string };
export type ConfirmationInput = { token: string };

export type RegistrationStatus = {
  username: string;
  email: string;
  expiresAt: string;
  resendAvailableAt: string;
  resendAfterSeconds: number;
};

export type LoginFailure = {
  remainingAttempts: number | null;
  lockoutUntil: string | null;
};

export type LoginFailureResponse = LoginFailure & { message: string };

// Account failures can include confirmation metadata; non-login failures omit lockout details.
export type AccountErrorResponse = {
  message?: string;
  remainingAttempts?: number | null;
  lockoutUntil?: string | null;
  registration?: RegistrationStatus | null;
};
// END server-side structures.

export async function getLoginState(signal?: AbortSignal): Promise<LoginState> {
  const response = await apiFetch('/auth/me', { signal, cache: 'no-store' });
  if (!response.ok) throw new Error('Unable to check your sign-in. Please try again.');
  return response.json();
}

export async function getRegistrationStatus(userId: string, signal?: AbortSignal): Promise<RegistrationStatus> {
  const response = await apiFetch(`/users/${encodeURIComponent(userId)}/confirmations`, { signal, cache: 'no-store' });
  if (!response.ok) throw new AccountError('Unable to load confirmation details. Please try again.', response.status);
  const confirmations: RegistrationStatus[] = await response.json();
  if (!confirmations.length) throw new Error('No active confirmation code. Request another email.');
  return confirmations[0];
}

async function postAccount(path: string, body?: BodyInit, contentType = 'application/json') {
  const response = await apiFetch(path, {
    method: 'POST',
    headers: { 'Content-Type': contentType },
    body,
  });
  if (!response.ok) {
    const error: AccountErrorResponse | null = await response.json().catch(() => null);
    const loginFailure = response.status === 401 && path === '/auth/login' ? parseLoginFailure(error) : undefined;
    let message = error?.message ?? 'Unable to complete your request. Please try again.';
    if (response.status === 401) {
      message = loginFailure
        ? loginFailureMessage(loginFailure) : 'Your session has expired. Log in to continue.';
    }
    if (response.status === 403) message = 'Your form has expired. Reload the page and log in again.';
    throw new AccountError(message, response.status, error?.registration, loginFailure);
  }
  return response;
}

export function registerAccount(registration: RegistrationInput) {
  return postAccount('/auth/signup', JSON.stringify(registration));
}

export function login(credentials: Credentials) {
  return postAccount('/auth/login', new URLSearchParams({ username: credentials.username, password: credentials.password }), 'application/x-www-form-urlencoded');
}

export async function confirmRegistration(token: string): Promise<LoginState> {
  await verifyEmail(token);
  return getLoginState();
}

export async function verifyEmail(token: string): Promise<void> {
  // Fetch follows the API's 303; React controls page navigation after refreshing session state.
  const confirmation: ConfirmationInput = { token };
  await postAccount('/auth/me/verify', JSON.stringify(confirmation));
}

export async function resendConfirmation(userId: string): Promise<RegistrationStatus> {
  const response = await postAccount(`/users/${encodeURIComponent(userId)}/confirmations`);
  return response.json();
}

export function logout() {
  return postAccount('/auth/logout');
}

