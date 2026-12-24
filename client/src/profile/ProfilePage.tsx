import { useSession } from '../auth/api';
import { usePageNavigation } from '../routing/usePageNavigation';
import { ProfileScreen } from '../screens/ProfileScreen';

export function ProfilePage() {
  const session = useSession();
  const goTo = usePageNavigation();
  if (session.auth?.state !== 'AUTHENTICATED') return null;

  return <div className="profile-layout">
    <ProfileScreen key={session.auth.username} username={session.auth.username} userId={session.auth.userId}
      onBack={() => goTo('/')} onBusyChange={session.setPageBusy} onSessionExpired={session.retrySession} />
  </div>;
}
