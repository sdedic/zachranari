import { useEffect, useRef } from 'react';
import type { ReactElement, ReactNode } from 'react';

type Props = {
  /** Short label displayed above the heading. */
  eyebrow: string;
  /** Panel heading; receives focus on mount and when its text changes. */
  title: string;
  /** Introductory text displayed below the heading. */
  description: string;
  /** Disables the panel's back button; callers disable their own form controls. */
  busy: boolean;
  /** Handles the "Back to introduction" button; navigation belongs to the caller. */
  onBack: () => void;
  /** Form fields, notices, or other panel content. */
  children: ReactNode;
  /** Footer controls for switching account pages or returning home. */
  switchLink: ReactNode;
  /** Replaces the default note about staying signed in after email confirmation. */
  persistenceNote?: ReactNode;
};

/**
 * Shared panel for account forms, including the profile editor.
 * Supplies headings, back navigation, and footer slots; requires no providers.
 * Render one per page because its heading uses the fixed id "auth-title".
 */
export function AccountPanel({ eyebrow, title, description, busy, onBack, children, switchLink, persistenceNote }: Props): ReactElement {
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
