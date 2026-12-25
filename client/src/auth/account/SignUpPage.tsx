import { useLocation, useNavigate } from 'react-router';
import { useAccountActions } from './AccountActionsContext';
import { useSubmission } from '../../feedback/useSubmission';
import { useFlashMessage } from '../../feedback/FlashMessages';
import { usePageNavigation } from '../../routing/usePageNavigation';
import { useState } from 'react';
import type { FormEvent, ReactElement } from 'react';
import type { RegistrationInput } from '..';
import { AccountPanel } from './AccountPanel';
import { PasswordField, UsernameField } from './AccountFields';

export function SignUpPage(): ReactElement {
  const authentication = useAccountActions();
  const { busy, error, run } = useSubmission();
  const flash = useFlashMessage();
  const goTo = usePageNavigation();
  const navigate = useNavigate();
  const location = useLocation();
  const [validationError, setValidationError] = useState('');

  function signUp(registration: RegistrationInput): Promise<void> {
    return run(async () => {
      const result = await authentication.signUp(registration);
      if (result.outcome === 'login-required') {
        flash(`Your account was created and a confirmation email is queued. Log in to continue. ${result.error}`);
        void navigate('/auth/login', { replace: true, state: location.state });
      } else {
        flash(result.outcome === 'confirmation-required'
          ? 'Your confirmation email is queued for delivery.' : 'Your account is ready. Welcome to the team.');
      }
      // AccountRoute handles successful sign-in and pending confirmation transitions.
    });
  }

  function submit(event: FormEvent<HTMLFormElement>): void {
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
    void signUp(credentials);
  }

  const displayedError = validationError || error;

  return (
    <AccountPanel
      eyebrow="YOUR PLACE ON THE TEAM"
      title="Join the team."
      description="Create your account. We’ll email a code to confirm your address."
      busy={busy}
      onBack={() => goTo('/')}
      switchLink={<>Already on the team? <button className="text-button" disabled={busy} onClick={() => goTo('/auth/login')}>Login</button></>}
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
