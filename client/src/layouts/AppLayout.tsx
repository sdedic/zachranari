import { useEffect } from 'react';
import { Outlet, useLocation } from 'react-router';
import { useSession } from '../auth/api';
import { SiteHeader } from '../components/SiteHeader';
import { routeAccess } from '../auth/routing';

export function AppLayout() {
  const session = useSession();
  const location = useLocation();

  useEffect(() => {
    if (location.hash === '#games') document.getElementById('games')?.scrollIntoView();
    else window.scrollTo(0, 0);
  }, [location.pathname, location.hash]);

  return <main className="shell">
    <SiteHeader auth={session.auth} sessionError={session.sessionError} busy={session.busy}
      onNavigate={session.clearFeedback} onSignOut={() => void session.signOut()} />
    {session.sessionError && <div className="connection-warning" role="alert">
      {session.sessionError}
      <button className="text-button" onClick={session.retrySession}>Retry connection</button>
    </div>}
    {session.notice && <p className="notice" role="status">{session.notice}</p>}
    {session.formError && !['anonymous', 'pending'].includes(routeAccess(location.pathname)) && (
      <p className="error-message" role="alert">{session.formError}</p>
    )}
    <Outlet />
    <footer><span>FIREFIGHTERS</span><span>Ready for what comes next.</span></footer>
  </main>;
}
