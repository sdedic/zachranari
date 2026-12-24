export type LoginFailure = {
  remainingAttempts: number | null;
  lockoutUntil: string | null;
};

export function parseLoginFailure(payload: unknown): LoginFailure {
  const value = payload !== null && typeof payload === 'object'
    ? payload as Record<string, unknown> : {};
  const remainingAttempts = typeof value.remainingAttempts === 'number'
    && Number.isSafeInteger(value.remainingAttempts) && value.remainingAttempts >= 0
    ? value.remainingAttempts : null;
  const lockoutUntil = typeof value.lockoutUntil === 'string'
    && Number.isFinite(Date.parse(value.lockoutUntil)) ? value.lockoutUntil : null;
  return { remainingAttempts, lockoutUntil };
}

export function loginFailureMessage(failure: LoginFailure): string {
  if (failure.remainingAttempts === 0) {
    return failure.lockoutUntil
      ? `Too many incorrect passwords. Try again after ${new Date(failure.lockoutUntil).toLocaleString()}.`
      : 'Too many incorrect passwords. Your account is temporarily locked. Try again later.';
  }
  const message = 'The username or password is incorrect.';
  if (failure.remainingAttempts === null) return message;
  const attempts = failure.remainingAttempts === 1 ? 'attempt' : 'attempts';
  return `${message} ${failure.remainingAttempts} ${attempts} remaining before a temporary lockout.`;
}
