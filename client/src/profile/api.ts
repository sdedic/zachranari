import { apiFetch } from '../api/http';
import { AccountError, verifyEmail } from '../auth';
import type { RegistrationStatus } from '../auth';

// BEGIN server-side structures: profile requests and responses.
export type ProfileLinks = {
  self: string;
  confirmations: string;
  emailChange?: string;
};

export type Profile = {
  userId: string;
  username: string;
  title: string;
  email: string;
  proposedEmail: string | null;
  emailVerified: boolean;
  emailConfirmation: RegistrationStatus | null;
  links: ProfileLinks;
};

export type ProfileUpdate = {
  title: string;
  email: string;
  currentPassword: string;
  password: string;
  passwordConfirmation: string;
};

export type ProfileErrorResponse = {
  message?: string;
  remainingAttempts?: number | null;
  lockoutUntil?: string | null;
  registration?: RegistrationStatus | null;
};
// END server-side structures.

async function request(path: string, options: RequestInit = {}): Promise<Response> {
  const response = await apiFetch(path, options);
  if (!response.ok) {
    const error: ProfileErrorResponse | null = await response.json().catch(() => null);
    let message = error?.message ?? 'Unable to update your profile. Please try again.';
    if (response.status === 401) message = 'Your session has expired. Log in again.';
    if (response.status === 403) message = 'Reload the page and check that your email is confirmed.';
    if (error?.lockoutUntil) message += ` Password verification is locked until ${new Date(error.lockoutUntil).toLocaleTimeString()}.`;
    else if (typeof error?.remainingAttempts === 'number') message += ` ${error.remainingAttempts} attempts remaining.`;
    throw new AccountError(message, response.status, error?.registration);
  }
  return response;
}

function userPath(userId: string) { return `/users/${encodeURIComponent(userId)}`; }

export async function getProfile(userId: string, signal?: AbortSignal): Promise<Profile> {
  const response = await request(userPath(userId), { signal, cache: 'no-store' });
  return response.json();
}

export async function updateProfile(userId: string, update: ProfileUpdate): Promise<Profile> {
  const response = await request(userPath(userId), { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(update) });
  return response.json();
}

export async function confirmEmailChange(userId: string, token: string): Promise<Profile> {
  await verifyEmail(token);
  return getProfile(userId);
}

export async function resendEmailChange(profile: Profile): Promise<Profile> {
  await request(profile.links.confirmations, { method: 'POST' });
  const response = await request(profile.links.self, { cache: 'no-store' });
  return response.json();
}

export async function cancelEmailChange(profile: Profile): Promise<Profile> {
  if (profile.links.emailChange) await request(profile.links.emailChange, { method: 'DELETE' });
  const response = await request(profile.links.self, { cache: 'no-store' });
  return response.json();
}
