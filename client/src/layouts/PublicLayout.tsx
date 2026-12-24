import { Outlet, useLocation } from 'react-router';
import { useSession } from '../auth/api';
import { GamePreviewSection } from '../components/GamePreviewSection';
import { Introduction } from '../components/Introduction';
import { usePageNavigation } from '../routing/usePageNavigation';

export function PublicLayout() {
  const session = useSession();
  const location = useLocation();
  const goTo = usePageNavigation();

  return <>
    <div className="hero-layout">
      <Introduction auth={session.auth} canSignIn={session.auth?.state === 'ANONYMOUS' && !session.sessionError}
        busy={session.busy} focusHeading={location.pathname === '/'}
        onSignUp={() => goTo('/auth/signup')} onExplore={session.clearFeedback} />
      <Outlet />
    </div>
    <GamePreviewSection />
  </>;
}
