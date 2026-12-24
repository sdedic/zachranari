import { useState } from 'react';
import type { FormEvent } from 'react';
import type { RegistrationInput } from '../auth/api';
import { AccountPanel } from '../components/AccountPanel';
import { PasswordField, UsernameField } from '../components/AccountFields';

type Props = {
  busy: boolean;
  error: string;
  onSignUp: (credentials: RegistrationInput) => Promise<void>;
  onBack: () => void;
  onLogin: () => void;
};

export function SignUpScreen({ busy, error, onSignUp, onBack, onLogin }: Props) {
  const [validationError, setValidationError] = useState('');

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (busy) return;
    const data = new FormData(event.currentTarget);
    const credentials = {
      username: String(data.get('username')).trim().toLowerCase(),
      password: String(data.get('password')),
      email: String(data.get('email')).trim().toLowerCase(),
    };

    if (credentials.password !== data.get('confirmPassword')) {
      setValidationError('Your passwords do not match.');
      return;
    }
    if (new TextEncoder().encode(credentials.password).length > 72) {
      setValidationError('Your password must be at most 72 UTF-8 bytes.');
      return;
    }
    setValidationError('');
    void onSignUp(credentials);
  }

  const displayedError = validationError || error;

  return (
    <AccountPanel
      eyebrow="YOUR PLACE ON THE TEAM"
      title="Join the team."
      description="Create your account. We’ll email a code to confirm your address."
      busy={busy}
      onBack={onBack}
      switchLink={<>Already on the team? <button className="text-button" disabled={busy} onClick={onLogin}>Login</button></>}
    >
      <form onSubmit={submit}>
        <fieldset disabled={busy}>
          <UsernameField creatingAccount />
          <label htmlFor="email">Email address</label>
          <input id="email" name="email" type="email" autoComplete="email" required maxLength={254}
            aria-describedby="email-help" />
          <small id="email-help">We’ll send your registration confirmation code here.</small>
          <PasswordField creatingAccount />
          <label htmlFor="confirm-password">Confirm password</label>
          <input
            id="confirm-password"
            name="confirmPassword"
            type="password"
            autoComplete="new-password"
            required
            maxLength={72}
          />
          {displayedError && <p className="error-message" role="alert">{displayedError}</p>}
          <button className="button primary submit" type="submit">
            {busy ? 'Please wait…' : 'Send confirmation code'} <span aria-hidden="true">↗</span>
          </button>
        </fieldset>
      </form>
    </AccountPanel>
  );
}
