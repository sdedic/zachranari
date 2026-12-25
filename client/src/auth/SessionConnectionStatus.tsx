import { useSession } from '.';

/**
 * Shows the initial session check or a connection error with a retry button.
 * Renders nothing once the session is known and there is no connection error.
 * Requires SessionProvider; place in a shared layout to keep retry available.
 */
export function SessionConnectionStatus() {
  const { auth, loading, error, refresh } = useSession();
  if (!auth && loading) return <p className="muted" role="status">Checking sign-in…</p>;
  if (!error) return null;
  return <div className="connection-warning" role="alert">
    {error}
    <button className="text-button" onClick={() => void refresh()}>Retry connection</button>
  </div>;
}
