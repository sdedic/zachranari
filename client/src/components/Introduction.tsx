import { useEffect, useRef } from 'react';
import type { ReactElement } from 'react';
import { Link } from 'react-router';
import { useSession } from '../auth';

type Props = {
  focusHeading: boolean;
};

export function Introduction({ focusHeading }: Props): ReactElement {
  const { auth } = useSession();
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
        {auth?.state === 'ANONYMOUS' && (
          <Link className="button primary" to="/auth/signup">
            Join the team <span aria-hidden="true">↗</span>
          </Link>
        )}
        <Link className="button subtle" to="/#games">
          Explore games <span aria-hidden="true">↓</span>
        </Link>
      </div>
      <p className="hero-note">A browser game. A shared sense of purpose.</p>
    </section>
  );
}
