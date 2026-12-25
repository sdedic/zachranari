import { Navigate, Outlet, useLocation } from 'react-router';
import { useSession } from '.';
import { returnDestination, routeAccess, routeRedirect } from '../routing/routing';

/**
 * Guards nested routes and renders their Outlet when account access is allowed.
 * Public pages remain available during session checks and connection failures;
 * other pages show a status/retry message or redirect to login/confirmation.
 * Redirects preserve the intended destination in location.state.returnTo.
 * Requires SessionProvider and a React Router; use as a parent route element.
 */
export function AccountRoute() {
  const { auth, error, refresh } = useSession();
  const location = useLocation();
  const access = routeAccess(location.pathname);
  if (access === 'public') return <Outlet />;
  if (error) return <div role="status">
    <p className="muted">Reconnect to check access to this page.</p>
    <button className="text-button" onClick={() => void refresh()}>Retry connection</button>
  </div>;
  if (!auth) return <p className="muted" role="status">Checking sign-in…</p>;

  const returnTo = access === 'confirmed'
    ? location.pathname + location.search + location.hash
    : returnDestination(location.state?.returnTo);
  const redirect = routeRedirect(access, auth.state, returnTo);
  if (redirect) return <Navigate to={redirect} replace state={{ returnTo }} />;
  return <Outlet />;
}
