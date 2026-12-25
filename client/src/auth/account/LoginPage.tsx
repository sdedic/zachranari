import { useAccountActions } from './AccountActionsContext';
import { useSubmission } from '../../feedback/useSubmission';
import { useFlashMessage } from '../../feedback/FlashMessages';
import { usePageNavigation } from '../../routing/usePageNavigation';
import type { FormEvent, ReactElement } from 'react';
import { AccountPanel } from './AccountPanel';
import { PasswordField, UsernameField } from './AccountFields';

export function LoginPage(): ReactElement {
  const authentication = useAccountActions();
  const { busy, error, run } = useSubmission();
  const flash = useFlashMessage();
  const goTo = usePageNavigation();

  function submit(event: FormEvent<HTMLFormElement>): void {
    event.preventDefault();
    if (busy) return;
    const data = new FormData(event.currentTarget);
    void run(async () => {
      const state = await authentication.signIn({
        username: String(data.get('username')).trim().toLowerCase(),
        password: String(data.get('password')),
      });
      flash(state.state === 'REGISTRATION_PENDING'
        ? 'Confirm your email to complete registration.' : 'Welcome back. You are signed in.');
    });
  }

  return (
    <AccountPanel
      eyebrow="BACK TO BASE"
      title="Welcome back."
      description="Log in to your Firefighters account."
      busy={busy}
      onBack={() => goTo('/')}
      switchLink={<>New to Firefighters? <button className="text-button" disabled={busy} onClick={() => goTo('/auth/signup')}>Sign up</button></>}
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
