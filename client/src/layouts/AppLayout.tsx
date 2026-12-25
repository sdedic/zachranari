import { useEffect } from 'react';
import type { ReactElement } from 'react';
import { Outlet, useLocation } from 'react-router';
import { FlashMessageHost } from '../feedback/FlashMessages';
import { SiteHeader } from '../components/SiteHeader';

export function AppLayout(): ReactElement {
  const location = useLocation();

  useEffect(() => {
    if (location.hash === '#games') document.getElementById('games')?.scrollIntoView();
    else window.scrollTo(0, 0);
  }, [location.pathname, location.hash]);

  return <main className="shell">
    <SiteHeader />
    <FlashMessageHost />
    <Outlet />
    <footer><span>FIREFIGHTERS</span><span>Ready for what comes next.</span></footer>
  </main>;
}
