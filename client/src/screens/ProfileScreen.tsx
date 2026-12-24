import { useEffect, useMemo, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { AccountError } from '../auth/api';
import { AccountPanel } from '../components/AccountPanel';
import * as api from '../profile/api';
import type { Profile } from '../profile/api';

type Props = {
  username: string;
  userId: string;
  onBack: () => void;
  onBusyChange: (busy: boolean) => void;
  onSessionExpired: () => void;
};

export function ProfileScreen({ username, userId, onBack, onBusyChange, onSessionExpired }: Props) {
  const [profile, setProfile] = useState<Profile | null>(null);
  const [title, setTitle] = useState('');
  const [email, setEmail] = useState('');
  const [currentPassword, setCurrentPassword] = useState('');
  const [password, setPassword] = useState('');
  const [confirmation, setConfirmation] = useState('');
  const [token, setToken] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [attempt, setAttempt] = useState(0);
  const [now, setNow] = useState(Date.now);
  const operation = useRef(false);
  const deadline = useMemo(() => Date.now() + (profile?.emailConfirmation?.resendAfterSeconds ?? 0) * 1000, [profile]);
  const remaining = Math.max(0, Math.ceil((deadline - now) / 1000));

  function applyProfile(value: Profile) {
    setProfile(value);
    setTitle(value.title);
    setEmail(value.email);
  }

  useEffect(() => {
    const timer = window.setInterval(() => setNow(Date.now()), 1000);
    return () => window.clearInterval(timer);
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    let active = true;
    const timer = window.setTimeout(() => controller.abort(), 10000);
    setError('');
    void api.getProfile(userId, controller.signal).then(value => {
      if (active) applyProfile(value);
    }).catch(error => {
      if (!active) return;
      setError(error instanceof Error ? error.message : 'Unable to load your profile.');
      if (error instanceof AccountError && error.status === 401) onSessionExpired();
    }).finally(() => window.clearTimeout(timer));
    return () => { active = false; controller.abort(); window.clearTimeout(timer); };
  }, [userId, attempt]);

  async function perform(action: () => Promise<Profile>, success: string) {
    if (operation.current) return;
    operation.current = true;
    setBusy(true);
    onBusyChange(true);
    setError('');
    setNotice('');
    try {
      const value = await action();
      applyProfile(value);
      setCurrentPassword('');
      setPassword('');
      setConfirmation('');
      setToken('');
      setNotice(success);
    } catch (error) {
      setError(error instanceof Error ? error.message : 'Unable to save your profile.');
      if (error instanceof AccountError) {
        if (error.status === 401) onSessionExpired();
        if (error.registration) setProfile(current => current ? { ...current, emailConfirmation: error.registration ?? null } : current);
      }
    } finally {
      operation.current = false;
      setBusy(false);
      onBusyChange(false);
    }
  }

  function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (password !== confirmation) { setError('The new passwords do not match.'); return; }
    const changingEmail = profile && email.trim().toLowerCase() !== profile.email && email.trim().toLowerCase() !== profile.proposedEmail;
    void perform(() => api.updateProfile(userId, { title, email, currentPassword, password, passwordConfirmation: confirmation }),
      changingEmail ? 'Profile saved. Check your proposed email for a confirmation code.' : 'Your profile has been saved.');
  }

  return <AccountPanel eyebrow="YOUR ACCOUNT" title="Your profile."
    description={`Manage the profile and sign-in details for ${username}.`} busy={busy} onBack={onBack}
    persistenceNote="Your current email stays active until you confirm a new address."
    switchLink={<button className="text-button" disabled={busy} onClick={onBack}>Return to home</button>}>
    {error && <p className="error-message" role="alert">{error}</p>}
    {notice && <p className="notice" role="status">{notice}</p>}
    {!profile ? <>
      <p role="status">{error ? 'Your profile could not be loaded.' : 'Loading your profile…'}</p>
      {error && <button className="button subtle" onClick={() => setAttempt(value => value + 1)}>Retry</button>}
    </> : <>
      <form id="email-confirmation-form" onSubmit={event => {
        event.preventDefault();
        void perform(() => api.confirmEmailChange(userId, token.trim().toUpperCase()), 'Your new email is confirmed.');
      }} />
      <form onSubmit={save}>
        <fieldset disabled={busy}>
          <label htmlFor="profile-title">Title</label>
          <input id="profile-title" value={title} onChange={event => setTitle(event.target.value)} maxLength={120} />
          <label htmlFor="profile-email">Email</label>
          <input id="profile-email" type="email" autoComplete="email" required maxLength={254}
            value={email} onChange={event => setEmail(event.target.value)} readOnly={!!profile.proposedEmail}
            aria-describedby="email-change-help" />
          <small id="email-change-help">{profile.proposedEmail
            ? 'Confirm or cancel the pending change before editing your email again.'
            : 'Editing this address sends a confirmation code to the new email.'}</small>
          {profile.proposedEmail && <section aria-labelledby="pending-email-heading">
            <h3 id="pending-email-heading">Pending email change</h3>
            <label htmlFor="profile-proposed-email">Proposed email</label>
            <input id="profile-proposed-email" type="email" value={profile.proposedEmail} readOnly />
            <button type="button" className="button subtle submit" disabled={busy}
              onClick={() => void perform(() => api.cancelEmailChange(profile), 'Email change cancelled. All confirmation codes have been discarded.')}>
              Cancel email change
            </button>
            <fieldset disabled={busy}>
              <label htmlFor="profile-email-token">Confirmation code</label>
              <input id="profile-email-token" form="email-confirmation-form" autoComplete="one-time-code" autoCapitalize="characters" spellCheck={false}
                required minLength={10} maxLength={10} pattern="[A-Za-z2-9]{10}" value={token} onChange={event => setToken(event.target.value)} />
              {profile.emailConfirmation && <small>Latest code expires at {new Date(profile.emailConfirmation.expiresAt).toLocaleTimeString()}.</small>}
              <button type="submit" form="email-confirmation-form" className="button primary submit">Confirm new email</button>
            </fieldset>
            <button type="button" className="button subtle submit" disabled={busy || remaining > 0}
              onClick={() => void perform(() => api.resendEmailChange(profile), 'A new confirmation email is queued for delivery.')}>
              {remaining > 0 ? `Resend code in ${remaining}s` : 'Resend confirmation code'}
            </button>
          </section>}
          <h3>Change password</h3>
          <p className="muted">Leave these fields empty to keep your password.</p>
          <label htmlFor="profile-current-password">Current password</label>
          <input id="profile-current-password" type="password" autoComplete="current-password"
            value={currentPassword} onChange={event => setCurrentPassword(event.target.value)} required={!!(password || confirmation)} />
          <label htmlFor="profile-password">New password</label>
          <input id="profile-password" type="password" autoComplete="new-password" minLength={12}
            value={password} onChange={event => setPassword(event.target.value)} required={!!(currentPassword || confirmation)}
            aria-describedby="profile-password-help" />
          <small id="profile-password-help">Use at least 12 characters and at most 72 UTF-8 bytes. Changing your password signs out your other sessions.</small>
          <label htmlFor="profile-password-confirmation">Confirm new password</label>
          <input id="profile-password-confirmation" type="password" autoComplete="new-password"
            value={confirmation} onChange={event => setConfirmation(event.target.value)} required={!!(password || currentPassword)} />
          <button className="button primary submit" type="submit">{busy ? 'Please wait…' : 'Save profile'}</button>
        </fieldset>
      </form>
    </>}
  </AccountPanel>;
}
