import { useEffect, useMemo, useState } from 'react';
import type { FormEvent } from 'react';
import type { RegistrationStatus } from '../auth/api';
import { AccountPanel } from '../components/AccountPanel';

type Props = {
  registration: RegistrationStatus;
  busy: boolean;
  error: string;
  onConfirm: (token: string) => Promise<void>;
  onResend: () => void;
  onBack: () => void;
  onSignOut: () => void;
};

type ScreenProps = Omit<Props, 'registration'> & {
  registration: RegistrationStatus | null;
  loadingError: string;
  onRetry: () => void;
};

export function ConfirmationScreen({ registration, loadingError, onRetry, ...props }: ScreenProps) {
  if (registration) return <ConfirmationForm {...props} registration={registration} />;
  return (
    <AccountPanel eyebrow="ONE LAST STEP" title="Confirm your email."
      description="Loading your confirmation details…" busy={props.busy} onBack={props.onBack}
      persistenceNote="Confirm your email to complete registration."
      switchLink={<button className="text-button" disabled={props.busy} onClick={props.onSignOut}>Sign out</button>}>
      {(loadingError || props.error) && <p className="error-message" role="alert">{loadingError || props.error}</p>}
      {loadingError && <>
        <button className="button subtle" disabled={props.busy} onClick={onRetry}>Retry</button>
        <button className="button subtle" disabled={props.busy} onClick={props.onResend}>Request a new confirmation email</button>
      </>}
    </AccountPanel>
  );
}

function ConfirmationForm({ registration, busy, error, onConfirm, onResend, onBack, onSignOut }: Props) {
  // Use the server's remaining delay rather than assuming matching browser/server clocks.
  const deadline = useMemo(() => Date.now() + registration.resendAfterSeconds * 1000, [registration]);
  const [now, setNow] = useState(Date.now);
  const remaining = Math.max(0, Math.ceil((deadline - now) / 1000));

  useEffect(() => {
    const timer = window.setInterval(() => setNow(Date.now()), 1000);
    return () => window.clearInterval(timer);
  }, []);

  function submit(event: FormEvent<HTMLFormElement>) {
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
