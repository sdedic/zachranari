import { Link } from 'react-router';

export function NotFoundPage() {
  return <section className="auth-panel">
    <h2>Page not found.</h2>
    <p className="muted">The page you requested does not exist.</p>
    <Link className="button primary" to="/">Return to home</Link>
  </section>;
}
