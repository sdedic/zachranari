import { Navigate, Outlet, useLocation } from 'react-router';
import { useSession } from './api';
import { returnDestination, routeAccess, routeRedirect } from './routing';

export function AccountRoute() {
  const { auth, sessionError, retrySession } = useSession();
  const location = useLocation();
  const access = routeAccess(location.pathname);
  if (access === 'public') return <Outlet />;
  if (sessionError) return <div role="status">
    <p className="muted">Reconnect to check access to this page.</p>
    <button className="text-button" onClick={retrySession}>Retry connection</button>
  </div>;
  if (!auth) return <p className="muted" role="status">Checking sign-in…</p>;

  const returnTo = access === 'confirmed'
    ? location.pathname + location.search + location.hash
    : returnDestination(location.state?.returnTo);
  const redirect = routeRedirect(access, auth.state, returnTo);
  if (redirect) return <Navigate to={redirect} replace state={{ returnTo }} />;
  return <Outlet />;
}
