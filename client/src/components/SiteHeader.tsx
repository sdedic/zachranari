import type { MouseEvent } from 'react';
import { Link, useLocation } from 'react-router';
import type { LoginState } from '../auth/api';

type Props = {
  auth: LoginState | null;
  sessionError: string;
  busy: boolean;
  onNavigate: () => void;
  onSignOut: () => void;
};

export function SiteHeader({ auth, sessionError, busy, onNavigate, onSignOut }: Props) {
  const location = useLocation();
  function followLink(event: MouseEvent<HTMLAnchorElement>) {
    if (busy) event.preventDefault();
    else onNavigate();
  }

  return (
    <header className="site-header">
      <Link className="brand" to="/" aria-label="Firefighters home" onClick={followLink} aria-disabled={busy}>
        <span className="cross" aria-hidden="true">+</span> FIREFIGHTERS
      </Link>
      <nav aria-label="Main navigation">
        <Link to="/#games" onClick={followLink} aria-disabled={busy}>Explore games</Link>
        {auth && auth.state !== 'ANONYMOUS' ? <>
          {auth.state === 'AUTHENTICATED'
            ? <Link className="account-name" to="/profile" onClick={followLink} aria-disabled={busy}>{auth.username}</Link>
            : <span className="account-name">{auth.username}</span>}
          {auth.state === 'REGISTRATION_PENDING' && <Link className="button primary small" to="/auth/confirm" state={location.state}
            onClick={followLink} aria-disabled={busy}>Confirm email</Link>}
          <button className="button subtle small" onClick={onSignOut} disabled={busy}>Sign out</button>
        </> : !sessionError && (auth ? <>
          <Link className="button subtle small" to="/auth/login" state={location.state} onClick={followLink} aria-disabled={busy}>Login</Link>
          <Link className="button primary small" to="/auth/signup" state={location.state} onClick={followLink} aria-disabled={busy}>Sign up</Link>
        </> : <span className="muted" role="status">Checking sign-in…</span>)}
      </nav>
    </header>
  );
}
