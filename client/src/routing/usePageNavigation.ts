import { useLocation, useNavigate } from 'react-router';

export function usePageNavigation() {
  const navigate = useNavigate();
  const location = useLocation();

  return (path: string) => {
    void navigate(path, { state: location.state });
  };
}
