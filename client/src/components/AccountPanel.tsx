import { useEffect, useRef } from 'react';
import type { ReactNode } from 'react';

type Props = {
  eyebrow: string;
  title: string;
  description: string;
  busy: boolean;
  onBack: () => void;
  children: ReactNode;
  switchLink: ReactNode;
  persistenceNote?: ReactNode;
};

export function AccountPanel({ eyebrow, title, description, busy, onBack, children, switchLink, persistenceNote }: Props) {
  const heading = useRef<HTMLHeadingElement>(null);

  useEffect(() => { heading.current?.focus(); }, [title]);

  return (
    <section className="auth-panel" aria-labelledby="auth-title">
      <button className="text-button back" onClick={onBack} disabled={busy}>
        ← Back to introduction
      </button>
      <p className="eyebrow">{eyebrow}</p>
      <h2 id="auth-title" ref={heading} tabIndex={-1}>{title}</h2>
      <p className="muted">{description}</p>
      {children}
      <p className="persistence-note">
        {persistenceNote ?? 'After email confirmation, you’ll stay signed in on this browser until your login expires or you sign out. Sign out on shared devices.'}
      </p>
      <p className="auth-switch">{switchLink}</p>
    </section>
  );
}
