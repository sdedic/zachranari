import { useLocation, useNavigate } from 'react-router';
import { useSession } from '../auth/api';

export function usePageNavigation() {
  const session = useSession();
  const navigate = useNavigate();
  const location = useLocation();

  return (path: string) => {
    if (session.busy) return;
    session.clearFeedback();
    void navigate(path, { state: location.state });
  };
}
