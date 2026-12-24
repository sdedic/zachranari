import { Link } from 'react-router';
import { useSession } from '../auth/api';

export function NotFoundPage() {
  const session = useSession();

  return <section className="auth-panel">
    <h2>Page not found.</h2>
    <p className="muted">The page you requested does not exist.</p>
    <Link className="button primary" to="/" onClick={session.clearFeedback}>Return to home</Link>
  </section>;
}
