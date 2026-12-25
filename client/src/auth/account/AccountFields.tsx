import type { ReactElement } from 'react';

export function UsernameField({ creatingAccount = false }: { creatingAccount?: boolean }): ReactElement {
  return (
    <>
      <label htmlFor="username">Username</label>
      <input
        id="username"
        name="username"
        autoComplete="username"
        autoCapitalize="none"
        spellCheck={false}
        required
        minLength={3}
        maxLength={40}
        pattern="[A-Za-z0-9_]{3,40}"
        aria-describedby={creatingAccount ? 'username-help' : undefined}
      />
      {creatingAccount && (
        <small id="username-help">3–40 letters, numbers or underscores. Case insensitive.</small>
      )}
    </>
  );
}

export function PasswordField({ creatingAccount = false }: { creatingAccount?: boolean }): ReactElement {
  return (
    <>
      <label htmlFor="password">Password</label>
      <input
        id="password"
        name="password"
        type="password"
        autoComplete={creatingAccount ? 'new-password' : 'current-password'}
        required
        minLength={creatingAccount ? 12 : undefined}
        maxLength={72}
        aria-describedby={creatingAccount ? 'password-help' : undefined}
      />
      {creatingAccount && (
        <small id="password-help">At least 12 characters; at most 72 UTF-8 bytes.</small>
      )}
    </>
  );
}
