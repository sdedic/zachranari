import type { FormEvent } from 'react';
import type { Credentials } from '../auth/api';
import { AccountPanel } from '../components/AccountPanel';
import { PasswordField, UsernameField } from '../components/AccountFields';

type Props = {
  busy: boolean;
  error: string;
  onLogin: (credentials: Credentials) => Promise<void>;
  onBack: () => void;
  onSignUp: () => void;
};

export function LoginScreen({ busy, error, onLogin, onBack, onSignUp }: Props) {
  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (busy) return;
    const data = new FormData(event.currentTarget);
    void onLogin({
      username: String(data.get('username')).trim().toLowerCase(),
      password: String(data.get('password')),
    });
  }

  return (
    <AccountPanel
      eyebrow="BACK TO BASE"
      title="Welcome back."
      description="Log in to your Firefighters account."
      busy={busy}
      onBack={onBack}
      switchLink={<>New to Firefighters? <button className="text-button" disabled={busy} onClick={onSignUp}>Sign up</button></>}
    >
      <form onSubmit={submit}>
        <fieldset disabled={busy}>
          <UsernameField />
          <PasswordField />
          {error && <p className="error-message" role="alert">{error}</p>}
          <button className="button primary submit" type="submit">
            {busy ? 'Please wait…' : 'Login'} <span aria-hidden="true">↗</span>
          </button>
        </fieldset>
      </form>
    </AccountPanel>
  );
}
