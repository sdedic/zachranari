import { Link, useLocation } from 'react-router';
import type { ReactElement } from 'react';
import { SessionConnectionStatus, useSession, useSignOut } from '../auth';
import { useSubmission } from '../feedback/useSubmission';
import { useFlashMessage } from '../feedback/FlashMessages';

export function SiteHeader(): ReactElement {
  const { auth } = useSession();
  const signOut = useSignOut();
  const signOutForm = useSubmission();
  const flash = useFlashMessage();
  const location = useLocation();

  function handleSignOut(): void {
    void signOutForm.run(async () => {
      await signOut();
      flash('You have been signed out.');
    });
  }

  return (
    <>
      <header className="site-header">
        <Link className="brand" to="/" aria-label="Firefighters home">
          <span className="cross" aria-hidden="true">+</span> FIREFIGHTERS
        </Link>
        <nav aria-label="Main navigation">
          <Link to="/#games">Explore games</Link>
          {auth && auth.state !== 'ANONYMOUS' ? <>
            {auth.state === 'AUTHENTICATED'
              ? <Link className="account-name" to="/profile">{auth.username}</Link>
              : <span className="account-name">{auth.username}</span>}
            {auth.state === 'REGISTRATION_PENDING' && <Link className="button primary small" to="/auth/confirm" state={location.state}>
              Confirm email</Link>}
            <button className="button subtle small" onClick={handleSignOut} disabled={signOutForm.busy}>Sign out</button>
        </> : auth ? <>
          <Link className="button subtle small" to="/auth/login" state={location.state}>Login</Link>
          <Link className="button primary small" to="/auth/signup" state={location.state}>Sign up</Link>
        </> : null}
      </nav>
    </header>
    {signOutForm.error && <p className="error-message" role="alert">{signOutForm.error}</p>}
    <SessionConnectionStatus />
    </>
  );
}
