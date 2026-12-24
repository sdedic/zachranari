import { useEffect, useRef } from 'react';
import { Link } from 'react-router';
import type { LoginState } from '../auth/api';

type Props = {
  auth: LoginState | null;
  canSignIn: boolean;
  busy: boolean;
  focusHeading: boolean;
  onSignUp: () => void;
  onExplore: () => void;
};

export function Introduction({ auth, canSignIn, busy, focusHeading, onSignUp, onExplore }: Props) {
  const heading = useRef<HTMLHeadingElement>(null);

  useEffect(() => {
    if (focusHeading) heading.current?.focus();
  }, [focusHeading]);

  return (
    <section className="intro" aria-labelledby="title">
      <p className="eyebrow">EVERY RESCUE STARTS WITH YOU</p>
      <h1 id="title" ref={heading} tabIndex={-1}>
        Make a<br /><span>difference.</span>
      </h1>
      <p className="description">
        A call for help. A team to bring together.<br />Your next rescue starts here.
      </p>
      <div className="hero-actions">
        {auth?.state === 'AUTHENTICATED' && (
          <span className="signed-in">
            <span className="dot connected" /> Signed in as <strong>{auth.username}</strong>
          </span>
        )}
        {canSignIn && (
          <button className="button primary" onClick={onSignUp} disabled={busy}>
            Join the team <span aria-hidden="true">↗</span>
          </button>
        )}
        <Link className="button subtle" to="/#games" aria-disabled={busy} onClick={event => {
          if (busy) event.preventDefault();
          else onExplore();
        }}>
          Explore games <span aria-hidden="true">↓</span>
        </Link>
      </div>
      <p className="hero-note">A browser game. A shared sense of purpose.</p>
    </section>
  );
}
