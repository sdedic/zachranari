import type { ReactElement } from 'react';
import { Outlet, useLocation } from 'react-router';
import { GamePreviewSection } from '../components/GamePreviewSection';
import { Introduction } from '../components/Introduction';

export function PublicLayout(): ReactElement {
  const location = useLocation();

  return <>
    <div className="hero-layout">
      <Introduction focusHeading={location.pathname === '/'} />
      <Outlet />
    </div>
    <GamePreviewSection />
  </>;
}
