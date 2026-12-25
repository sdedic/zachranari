import { useRegistrationConfirmation } from './useRegistrationConfirmation';
import { useAccountActions } from './AccountActionsContext';
import { useSubmission } from '../../feedback/useSubmission';
import { useFlashMessage } from '../../feedback/FlashMessages';
import { usePageNavigation } from '../../routing/usePageNavigation';
import { useEffect, useMemo, useState } from 'react';
import type { FormEvent, ReactElement } from 'react';
import type { RegistrationStatus } from '..';
import { AccountPanel } from './AccountPanel';

type Props = {
  registration: RegistrationStatus;
  busy: boolean;
  error: string;
  notice: string;
  onConfirm: (token: string) => Promise<void>;
  onResend: () => void;
  onBack: () => void;
  onSignOut: () => void;
};

export function ConfirmationPage(): ReactElement {
  const confirmation = useRegistrationConfirmation();
  const { signOut } = useAccountActions();
  const signOutForm = useSubmission();
  const flash = useFlashMessage();
  const goTo = usePageNavigation();
  const { registration, loadingError } = confirmation;
  const busy = confirmation.busy || signOutForm.busy;
  const error = signOutForm.error || confirmation.error;

  function confirm(token: string): Promise<void> {
    return confirmation.confirm(token, () => flash('Your email is confirmed. Welcome to the team.'));
  }

  function logOut(): void {
    void signOutForm.run(async () => {
      await signOut();
      flash('You have been signed out.');
    });
  }

  if (registration) return <ConfirmationForm registration={registration} busy={busy} error={error}
    notice={confirmation.notice} onConfirm={confirm} onResend={() => void confirmation.resend()}
    onBack={() => goTo('/')} onSignOut={logOut} />;
  return (
    <AccountPanel eyebrow="ONE LAST STEP" title="Confirm your email."
      description="Loading your confirmation details…" busy={busy} onBack={() => goTo('/')}
      persistenceNote="Confirm your email to complete registration."
      switchLink={<button className="text-button" disabled={busy} onClick={logOut}>Sign out</button>}>
      {(loadingError || error) && <p className="error-message" role="alert">{loadingError || error}</p>}
      {loadingError && <>
        <button className="button subtle" disabled={busy} onClick={confirmation.retry}>Retry</button>
        <button className="button subtle" disabled={busy} onClick={() => void confirmation.resend()}>Request a new confirmation email</button>
      </>}
    </AccountPanel>
  );
}

function ConfirmationForm({ registration, busy, error, notice, onConfirm, onResend, onBack, onSignOut }: Props): ReactElement {
  // Use the server's remaining delay rather than assuming matching browser/server clocks.
  const deadline = useMemo(() => Date.now() + registration.resendAfterSeconds * 1000, [registration]);
  const [now, setNow] = useState(Date.now);
  const remaining = Math.max(0, Math.ceil((deadline - now) / 1000));

  useEffect(() => {
    const timer = window.setInterval(() => setNow(Date.now()), 1000);
    return () => window.clearInterval(timer);
  }, []);

  function submit(event: FormEvent<HTMLFormElement>): void {
    event.preventDefault();
    if (busy) return;
    const data = new FormData(event.currentTarget);
    void onConfirm(String(data.get('token')).trim().toUpperCase());
  }

  return (
    <AccountPanel
      eyebrow="ONE LAST STEP"
      title="Check your email."
      description={`Enter the 10-character code from the confirmation email to ${registration.email}.`}
      busy={busy}
      onBack={onBack}
      persistenceNote="Confirm your email to complete registration and enter the game."
      switchLink={<>Wrong account? <button className="text-button" disabled={busy} onClick={onSignOut}>Sign out</button></>}
    >
      {notice && <p className="notice" role="status">{notice}</p>}
      <form onSubmit={submit}>
        <fieldset disabled={busy}>
          <label htmlFor="confirmation-token">Confirmation code</label>
          <input id="confirmation-token" name="token" autoComplete="one-time-code" autoCapitalize="characters"
            spellCheck={false} required minLength={10} maxLength={10} pattern="[A-Za-z2-9]{10}"
            aria-describedby="confirmation-help" />
          <small id="confirmation-help">
            Latest code expires at {new Date(registration.expiresAt).toLocaleTimeString()}. Delivery may take a moment; check your spam folder too.
          </small>
          {error && <p className="error-message" role="alert">{error}</p>}
          <button className="button primary submit" type="submit">
            {busy ? 'Please wait…' : 'Confirm email'} <span aria-hidden="true">↗</span>
          </button>
        </fieldset>
      </form>
      <button className="button subtle submit" disabled={busy || remaining > 0} onClick={onResend}>
        {remaining > 0 ? `Resend code in ${remaining}s` : 'Resend confirmation code'}
      </button>
      <p className="persistence-note">Any confirmation code you received can be used until it expires.</p>
    </AccountPanel>
  );
}
